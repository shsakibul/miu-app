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

/** The free AI services Miu can use, tried in this order. */
data class Provider(
    val id: String,
    val name: String,
    val keysUrl: String,
    val base: String?,               // null = Gemini (native API)
    val preferred: List<String>,
    val freeOnly: Boolean = false,   // OpenRouter: only ":free" models
    val keyLooksLike: Regex,
    val steps: String,
)

object Providers {
    val all = listOf(
        Provider(
            "gemini", "Google Gemini", "https://aistudio.google.com/apikey", null, emptyList(),
            keyLooksLike = Regex("^(AIza[0-9A-Za-z_\\-]{30,}|AQ\\.[0-9A-Za-z_\\-.]{20,})$"),
            steps = "১. Gmail দিয়ে ঢোকো\n২. “Create API key” চাপো\n৩. কী-এর পাশের কপি বাটনে চাপো\n৪. মিউ-তে ফিরে এসো — নিজেই বসে যাবে",
        ),
        Provider(
            "groq", "Groq", "https://console.groq.com/keys", "https://api.groq.com/openai/v1",
            listOf("llama-3.3-70b-versatile", "meta-llama/llama-4-maverick-17b-128e-instruct", "meta-llama/llama-4-scout-17b-16e-instruct", "openai/gpt-oss-120b", "qwen/qwen3-32b"),
            keyLooksLike = Regex("^gsk_[0-9A-Za-z]{20,}$"),
            steps = "১. Google দিয়ে সাইন ইন করো\n২. “Create API Key” চাপো, যেকোনো নাম দাও\n৩. কী কপি করো (একবারই দেখায়)\n৪. মিউ-তে ফিরে এসো",
        ),
        Provider(
            "nvidia", "NVIDIA", "https://build.nvidia.com/settings/api-keys", "https://integrate.api.nvidia.com/v1",
            listOf("meta/llama-3.3-70b-instruct", "deepseek-ai/deepseek-v3.1", "qwen/qwen3-235b-a22b", "openai/gpt-oss-120b", "meta/llama-4-maverick-17b-128e-instruct"),
            keyLooksLike = Regex("^nvapi-[0-9A-Za-z_\\-]{20,}$"),
            steps = "১. “Log in / Sign up” — Google দিয়ে অ্যাকাউন্ট খোলো\n২. “Generate API Key” চাপো\n৩. “nvapi-” দিয়ে শুরু হওয়া কী কপি করো\n৪. মিউ-তে ফিরে এসো",
        ),
        Provider(
            "cohere", "Cohere", "https://dashboard.cohere.com/api-keys", "https://api.cohere.ai/compatibility/v1",
            listOf("command-a-03-2025", "command-r-plus-08-2024", "command-r7b-12-2024"),
            keyLooksLike = Regex("^[0-9A-Za-z]{40}$"),
            steps = "১. Google দিয়ে সাইন আপ করো\n২. “API Keys” পেজে ফ্রি “Trial key” থাকে, পাশের কপি বাটনে চাপো\n৩. মিউ-তে ফিরে এসো",
        ),
        Provider(
            "openrouter", "OpenRouter", "https://openrouter.ai/settings/keys", "https://openrouter.ai/api/v1",
            listOf("meta-llama/llama-3.3-70b-instruct:free", "google/gemma-3-27b-it:free", "deepseek/deepseek-chat-v3-0324:free", "qwen/qwen3-235b-a22b:free"),
            freeOnly = true,
            keyLooksLike = Regex("^sk-or-[0-9A-Za-z\\-]{20,}$"),
            steps = "১. Google দিয়ে সাইন ইন করো\n২. “Create API Key” চাপো\n৩. কী কপি করো\n৪. মিউ-তে ফিরে এসো\n(এখানে দিনে অল্প কিছু ফ্রি উত্তর পাওয়া যায়)",
        ),
    )

    fun byId(id: String) = all.first { it.id == id }

    /** Which provider a copied text belongs to (for automatic pasting). */
    fun detect(text: String): Provider? {
        val t = text.trim()
        if (t.length !in 20..200 || t.contains(' ')) return null
        return all.firstOrNull { it.keyLooksLike.matches(t) }
    }
}

/**
 * Miu's online brain. Tries each free service in turn; when one runs out of its
 * daily limit, the next one answers. Replies are streamed so Miu can start
 * speaking after the first sentence.
 */
class CloudBrain {
    @Volatile private var geminiWorking: String? = null
    private val pickedModel = mutableMapOf<String, String>()
    @Volatile var lastProvider: String = ""; private set

    data class Keys(val map: Map<String, String>, val geminiModel: String) {
        fun has(id: String) = map[id].orEmpty().isNotBlank()
        fun key(id: String) = map[id].orEmpty().trim()
        val any get() = map.values.any { it.isNotBlank() }
    }

    fun stream(keys: Keys, system: String, history: List<Msg>, search: Boolean = false): Flow<String> = flow {
        val hasImage = history.any { it.imageB64 != null }
        if (hasImage && !keys.has("gemini")) throw ApiError(0, "NO_GEMINI_IMAGE")
        val order = if (search) listOf("gemini", "groq-search") else Providers.all.map { it.id }
        val usable = order.filter { id ->
            val pid = if (id == "groq-search") "groq" else id
            keys.has(pid) && (!hasImage || pid == "gemini")
        }
        if (usable.isEmpty()) throw ApiError(0, if (search) "NO_SEARCH" else "NO_KEY")
        var lastErr: Throwable? = null
        for (id in usable) {
            var emitted = false
            try {
                val src = when (id) {
                    "gemini" -> gemini(keys, system, history, search)
                    "groq-search" -> openai(Providers.byId("groq"), keys.key("groq"), system, history, forceModel = "groq/compound")
                    else -> openai(Providers.byId(id), keys.key(id), system, history)
                }
                lastProvider = id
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

    /** Whole reply as one string (used for small background jobs like the memory diary). */
    suspend fun complete(keys: Keys, system: String, prompt: String): String {
        var out = ""
        stream(keys, system, listOf(Msg("user", prompt))).collect { out += it }
        return out
    }

    // ---------- Gemini ----------
    private fun geminiModels(pref: String) =
        listOfNotNull(geminiWorking, pref.ifBlank { null }, "gemini-flash-lite-latest", "gemini-3.1-flash-lite", "gemini-flash-latest", "gemini-2.5-flash-lite").distinct()

    private fun gemini(keys: Keys, system: String, history: List<Msg>, search: Boolean): Flow<String> = flow {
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
            put("generationConfig", JSONObject().put("temperature", 0.85).put("maxOutputTokens", 900))
            if (search) put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        }.toString()
        var last: Throwable? = null
        for (model in geminiModels(keys.geminiModel)) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"
            val c = open(url, body, mapOf("x-goog-api-key" to keys.key("gemini")))
            try {
                val code = c.responseCode
                if (code != 200) {
                    val err = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    last = ApiError(code, err.take(300))
                    if (code == 404 || (code == 400 && err.contains("model", true) && !search)) continue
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

    // ---------- OpenAI-compatible services (Groq, Cerebras, OpenRouter, Mistral) ----------
    private fun pickModel(p: Provider, key: String): String {
        pickedModel[p.id]?.let { return it }
        val ids = runCatching {
            val c = URL("${p.base}/models").openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            c.setRequestProperty("Authorization", "Bearer $key")
            val arr = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("data")
            (0 until arr.length()).map { arr.getJSONObject(it).getString("id") }
        }.getOrDefault(emptyList())
        val pool = if (p.freeOnly) ids.filter { it.endsWith(":free") } else ids
        val bad = listOf("whisper", "guard", "tts", "playai", "orpheus", "compound", "embed", "vision", "ocr", "moderation", "codestral")
        val pick = p.preferred.firstOrNull { it in pool }
            ?: pool.firstOrNull { id -> bad.none { id.contains(it, true) } && (id.contains("70b", true) || id.contains("large", true) || id.contains("small", true)) }
            ?: pool.firstOrNull { id -> bad.none { id.contains(it, true) } }
            ?: p.preferred.first()
        pickedModel[p.id] = pick
        return pick
    }

    private fun openai(p: Provider, key: String, system: String, history: List<Msg>, forceModel: String? = null): Flow<String> = flow {
        val model = forceModel ?: pickModel(p, key)
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        merged(history).forEach { msgs.put(JSONObject().put("role", if (it.role == "user") "user" else "assistant").put("content", it.text)) }
        val body = JSONObject().put("model", model).put("messages", msgs).put("stream", true)
            .put("temperature", 0.8).put("max_tokens", 900)
        if (model.contains("gpt-oss")) body.put("reasoning_effort", "low")
        if (p.id == "groq" && model.contains("qwen3")) body.put("reasoning_format", "hidden")
        val headers = mutableMapOf("Authorization" to "Bearer $key")
        if (p.id == "openrouter") { headers["HTTP-Referer"] = "https://github.com/shsakibul/miu-app"; headers["X-Title"] = "Miu" }
        val c = open("${p.base}/chat/completions", body.toString(), headers)
        try {
            val code = c.responseCode
            if (code != 200) {
                val err = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code == 404 || code == 400) pickedModel.remove(p.id)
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
        c.readTimeout = 40_000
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

    /** Quick key check for the settings page and onboarding. */
    suspend fun test(provider: String, key: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            var out = ""
            stream(Keys(mapOf(provider to key), ""), "Reply in Bengali with one short friendly sentence.", listOf(Msg("user", "হ্যালো"))).collect { out += it }
            true to "কাজ করছে: ${out.trim().take(60)}"
        } catch (e: Throwable) {
            false to friendly(e)
        }
    }

    companion object {
        fun friendly(e: Throwable): String = when {
            e is ApiError && e.message == "NO_KEY" -> "API কী দেওয়া হয়নি"
            e is ApiError && e.message == "NO_SEARCH" -> "সার্চের জন্য Gemini বা Groq কী লাগবে"
            e is ApiError && e.message == "NO_GEMINI_IMAGE" -> "ছবি বুঝতে Gemini কী লাগবে"
            e is ApiError && (e.code == 401 || e.code == 403) -> "API কী সঠিক নয় বা কাজ করছে না"
            e is ApiError && e.code == 429 -> "আজকের ফ্রি সীমা শেষ, একটু পরে চেষ্টা করো"
            e is ApiError && e.code == 402 -> "এই সার্ভিসে ফ্রি ক্রেডিট শেষ"
            e is ApiError && e.code >= 500 -> "সার্ভার ব্যস্ত, একটু পরে আবার বলো"
            e is ApiError -> "সমস্যা হলো (কোড ${e.code})"
            e is java.net.UnknownHostException || e is java.net.SocketTimeoutException || e is java.net.ConnectException -> "ইন্টারনেট সংযোগ নেই"
            else -> e.message?.take(80) ?: "অজানা সমস্যা"
        }
    }
}
