package com.shsakib.miu.brain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Msg(val role: String, val text: String, val imageB64: String? = null) // role: user | model

class ApiError(val code: Int, msg: String) : IOException(msg)

/**
 * Miu's online brain. Gemini first (best Bengali), Groq as automatic backup.
 * Replies are streamed so Miu can start speaking after the first sentence.
 */
class CloudBrain {
    @Volatile private var geminiWorking: String? = null
    @Volatile private var groqModel: String? = null
    @Volatile var lastProvider: String = ""; private set

    data class Keys(val gemini: String, val groq: String, val geminiModel: String)

    fun stream(keys: Keys, system: String, history: List<Msg>): Flow<String> = flow {
        val hasImage = history.any { it.imageB64 != null }
        val providers = buildList {
            if (keys.gemini.isNotBlank()) add("gemini")
            if (keys.groq.isNotBlank() && !hasImage) add("groq")
        }
        if (hasImage && keys.gemini.isBlank()) throw ApiError(0, "NO_GEMINI_IMAGE")
        if (providers.isEmpty()) throw ApiError(0, "NO_KEY")
        var lastErr: Throwable? = null
        for (p in providers) {
            var emitted = false
            try {
                val src = if (p == "gemini") gemini(keys, system, history) else groq(keys.groq, system, history)
                lastProvider = p
                src.collect { emitted = true; emit(it) }
                return@flow
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                lastErr = e
                if (emitted) throw e
            }
        }
        throw lastErr ?: ApiError(0, "unknown")
    }.flowOn(Dispatchers.IO)

    // ---------- Gemini ----------
    private fun geminiModels(pref: String) =
        listOfNotNull(geminiWorking, pref.ifBlank { null }, "gemini-flash-lite-latest", "gemini-3.1-flash-lite", "gemini-flash-latest", "gemini-2.5-flash-lite").distinct()

    private fun gemini(keys: Keys, system: String, history: List<Msg>): Flow<String> = flow {
        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            val contents = JSONArray()
            merged(history).forEach { m ->
                val parts = JSONArray()
                m.imageB64?.let { parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", it))) }
                parts.put(JSONObject().put("text", m.text))
                contents.put(JSONObject().put("role", if (m.role == "user") "user" else "model").put("parts", parts))
            }
            put("contents", contents)
            put("generationConfig", JSONObject().put("temperature", 0.85).put("maxOutputTokens", 800))
        }.toString()
        var last: Throwable? = null
        for (model in geminiModels(keys.geminiModel)) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"
            val c = open(url, body, mapOf("x-goog-api-key" to keys.gemini.trim()))
            try {
                val code = c.responseCode
                if (code != 200) {
                    val err = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    last = ApiError(code, err.take(300))
                    if (code == 404 || (code == 400 && err.contains("model", true))) continue
                    throw last
                }
                geminiWorking = model
                c.inputStream.bufferedReader().use { r ->
                    while (currentCoroutineContext().isActive) {
                        val line = r.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val js = runCatching { JSONObject(line.substring(5).trim()) }.getOrNull() ?: continue
                        val parts = js.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                        for (i in 0 until parts.length()) {
                            val p = parts.getJSONObject(i)
                            if (p.optBoolean("thought")) continue
                            val t = p.optString("text")
                            if (t.isNotEmpty()) emit(t)
                        }
                    }
                }
                return@flow
            } finally {
                c.disconnect()
            }
        }
        throw last ?: ApiError(404, "no gemini model")
    }

    // ---------- Groq (OpenAI-compatible) ----------
    private val groqPreferred = listOf(
        "llama-3.3-70b-versatile", "meta-llama/llama-4-maverick-17b-128e-instruct",
        "meta-llama/llama-4-scout-17b-16e-instruct", "openai/gpt-oss-120b", "openai/gpt-oss-20b", "qwen/qwen3-32b",
    )

    private fun groqPick(key: String): String {
        groqModel?.let { return it }
        val ids = runCatching {
            val c = URL("https://api.groq.com/openai/v1/models").openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            c.setRequestProperty("Authorization", "Bearer ${key.trim()}")
            val arr = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("data")
            (0 until arr.length()).map { arr.getJSONObject(it).getString("id") }
        }.getOrDefault(emptyList())
        val pick = groqPreferred.firstOrNull { it in ids }
            ?: ids.firstOrNull { id -> listOf("whisper", "guard", "tts", "playai", "orpheus", "compound").none { id.contains(it, true) } }
            ?: groqPreferred.first()
        groqModel = pick
        return pick
    }

    private fun groq(key: String, system: String, history: List<Msg>): Flow<String> = flow {
        val model = groqPick(key)
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        merged(history).forEach { msgs.put(JSONObject().put("role", if (it.role == "user") "user" else "assistant").put("content", it.text)) }
        val body = JSONObject().put("model", model).put("messages", msgs).put("stream", true)
            .put("temperature", 0.8).put("max_tokens", 800)
        if (model.contains("gpt-oss")) body.put("reasoning_effort", "low")
        if (model.contains("qwen3")) body.put("reasoning_format", "hidden")
        val c = open("https://api.groq.com/openai/v1/chat/completions", body.toString(), mapOf("Authorization" to "Bearer ${key.trim()}"))
        try {
            val code = c.responseCode
            if (code != 200) {
                val err = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code == 404 || code == 400) groqModel = null
                throw ApiError(code, err.take(300))
            }
            var inThink = false
            c.inputStream.bufferedReader().use { r ->
                while (currentCoroutineContext().isActive) {
                    val line = r.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.substring(5).trim()
                    if (data == "[DONE]") break
                    val js = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    var t = js.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")?.optString("content").orEmpty()
                    if (t.isEmpty() || t == "null") continue
                    if (t.contains("<think>")) { inThink = true; t = t.substringBefore("<think>") }
                    if (inThink) { if (t.contains("</think>")) { inThink = false; t = t.substringAfter("</think>") } else continue }
                    if (t.isNotEmpty()) emit(t)
                }
            }
        } finally {
            c.disconnect()
        }
    }

    private fun open(url: String, body: String, headers: Map<String, String>): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        return c
    }

    /** APIs want user/model turns alternating, starting with the user. */
    private fun merged(h: List<Msg>): List<Msg> {
        val out = mutableListOf<Msg>()
        for (m in h) {
            if (m.text.isBlank()) continue
            if (out.isNotEmpty() && out.last().role == m.role) out[out.size - 1] = Msg(m.role, out.last().text + "\n" + m.text, m.imageB64 ?: out.last().imageB64)
            else out += m
        }
        while (out.isNotEmpty() && out.first().role != "user") out.removeAt(0)
        return out
    }

    /** Quick key check for the settings page. */
    suspend fun test(provider: String, keys: Keys): String = withContext(Dispatchers.IO) {
        val k = if (provider == "gemini") keys.copy(groq = "") else keys.copy(gemini = "")
        try {
            var out = ""
            stream(k, "Reply in Bengali with one short friendly sentence.", listOf(Msg("user", "হ্যালো"))).collect { out += it }
            "✓ কাজ করছে: ${out.take(60)}"
        } catch (e: Throwable) {
            "✗ " + friendly(e)
        }
    }

    companion object {
        fun friendly(e: Throwable): String = when {
            e is ApiError && e.message == "NO_KEY" -> "API কী দেওয়া হয়নি"
            e is ApiError && e.message == "NO_GEMINI_IMAGE" -> "ছবি বুঝতে Gemini কী লাগবে"
            e is ApiError && (e.code == 401 || e.code == 403) -> "API কী সঠিক নয় বা কাজ করছে না"
            e is ApiError && e.code == 429 -> "আজকের ফ্রি সীমা শেষ, একটু পরে চেষ্টা করো"
            e is ApiError && e.code >= 500 -> "সার্ভার ব্যস্ত, একটু পরে আবার বলো"
            e is ApiError -> "সমস্যা হলো (কোড ${e.code})"
            e is java.net.UnknownHostException || e is java.net.SocketTimeoutException || e is java.net.ConnectException -> "ইন্টারনেট সংযোগ নেই"
            else -> e.message?.take(80) ?: "অজানা সমস্যা"
        }
    }
}
