package com.shsakib.miu.brain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Free, key-less lookup (Wikipedia, Bengali first then English). */
object WebSearch {
    suspend fun lookup(q: String): String? = withContext(Dispatchers.IO) { wiki("bn", q) ?: wiki("en", q) }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "MiuApp/0.1 (Android; SH Studio)")
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun wiki(lang: String, q: String): String? = try {
        val s = JSONObject(get("https://$lang.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=1&srsearch=${enc(q)}"))
        val arr = s.getJSONObject("query").getJSONArray("search")
        if (arr.length() == 0) null else {
            val title = arr.getJSONObject(0).getString("title")
            val e = JSONObject(get("https://$lang.wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&redirects=1&format=json&titles=${enc(title)}"))
            val pages = e.getJSONObject("query").getJSONObject("pages")
            val ex = pages.getJSONObject(pages.keys().next()).optString("extract")
            if (ex.isBlank()) null else "$title: ${ex.take(1500)}"
        }
    } catch (e: Exception) {
        null
    }
}
