package com.shsakib.miu.brain

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.shsakib.miu.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class ModelSpec(
    val id: String,
    val name: String,
    val desc: String,
    val url: String,
    val file: String,
    val sizeMb: Int,
)

object Models {
    val list = listOf(
        ModelSpec(
            "gemma4-e2b", "Gemma 4 E2B — সেরা (প্রস্তাবিত)",
            "Google-এর ওপেন-সোর্স মডেল (Apache 2.0)। বাংলা ভালো বোঝে, গল্প-আড্ডা আর কাজে সবচেয়ে চালাক। ৬ GB+ RAM ফোনের জন্য।",
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            "gemma-4-E2B-it.litertlm", 2580,
        ),
        ModelSpec(
            "qwen3-0.6b", "Qwen3 0.6B — ছোট ও দ্রুত",
            "খুব ছোট (Apache 2.0)। দ্রুত, কিন্তু বাংলা কম বোঝে। শুধু পরীক্ষার জন্য।",
            "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
            "Qwen3-0.6B.litertlm", 614,
        ),
        ModelSpec(
            "custom", "নিজের মডেল ফাইল (.litertlm)",
            "ব্রাউজারে নামানো যেকোনো .litertlm মডেল ফোন থেকে বেছে নাও।",
            "", "custom.litertlm", 0,
        ),
    )

    fun byId(id: String) = list.firstOrNull { it.id == id }
}

data class DlProgress(val done: Long, val total: Long, val status: String)

/** Downloads (once, over WiFi) and keeps the AI model files. */
class ModelManager(private val ctx: Context, private val store: Store) {
    private val dm = ctx.getSystemService(DownloadManager::class.java)
    private val prefs = ctx.getSharedPreferences("models", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var poller: Job? = null

    val progress = MutableStateFlow<Map<String, DlProgress>>(emptyMap())
    val importing = MutableStateFlow<Float?>(null)
    val tick = MutableStateFlow(0)

    private val dir: File
        get() = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "models").apply { mkdirs() }

    fun file(m: ModelSpec) = File(dir, m.file)
    private fun dlId(m: ModelSpec) = prefs.getLong("dl_" + m.id, -1L)
    fun downloading(m: ModelSpec) = dlId(m) != -1L
    fun isReady(m: ModelSpec) = !downloading(m) && file(m).let { it.exists() && it.length() > 50_000_000L }
    fun activePath(id: String): String? = Models.byId(id)?.takeIf { isReady(it) }?.let { file(it).absolutePath }

    init { if (Models.list.any { downloading(it) }) startPolling() }

    fun download(m: ModelSpec) {
        if (m.url.isEmpty() || downloading(m)) return
        file(m).delete()
        val s = store.value.settings
        val req = DownloadManager.Request(Uri.parse(m.url))
            .setTitle("মিউ-এর মাথা: ${m.name.substringBefore(" —")}")
            .setDescription("একবার নামালেই চিরকাল চলবে")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(ctx, "models", m.file)
            .setAllowedOverMetered(s.allowMobileData)
            .setAllowedOverRoaming(false)
        if (s.hfToken.isNotBlank()) req.addRequestHeader("Authorization", "Bearer ${s.hfToken.trim()}")
        val id = dm.enqueue(req)
        prefs.edit().putLong("dl_" + m.id, id).apply()
        startPolling()
    }

    fun cancel(m: ModelSpec) {
        val id = dlId(m)
        if (id != -1L) dm.remove(id)
        prefs.edit().remove("dl_" + m.id).apply()
        file(m).delete()
        progress.value = progress.value - m.id
        tick.value++
    }

    fun delete(m: ModelSpec) { cancel(m); file(m).delete(); tick.value++ }

    private fun startPolling() {
        if (poller?.isActive == true) return
        poller = scope.launch {
            while (isActive) {
                var any = false
                val map = progress.value.toMutableMap()
                for (m in Models.list) {
                    val id = dlId(m)
                    if (id == -1L) continue
                    any = true
                    dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                        if (!c.moveToFirst()) {
                            prefs.edit().remove("dl_" + m.id).apply(); map.remove(m.id); return@use
                        }
                        val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        when (st) {
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                prefs.edit().remove("dl_" + m.id).apply()
                                map[m.id] = DlProgress(total, total, "নামানো শেষ ✓")
                                tick.value++
                            }
                            DownloadManager.STATUS_FAILED -> {
                                prefs.edit().remove("dl_" + m.id).apply()
                                file(m).delete()
                                val why = when (reason) {
                                    401, 403 -> "অনুমতি লাগবে (Hugging Face টোকেন দাও)"
                                    404 -> "ফাইল পাওয়া যায়নি"
                                    DownloadManager.ERROR_INSUFFICIENT_SPACE -> "ফোনে জায়গা কম"
                                    else -> "ব্যর্থ হলো (কোড $reason) — আবার চেষ্টা করো"
                                }
                                map[m.id] = DlProgress(0, 0, why)
                                tick.value++
                            }
                            DownloadManager.STATUS_PAUSED -> map[m.id] = DlProgress(done, total, "থেমে আছে — WiFi-র অপেক্ষায়")
                            DownloadManager.STATUS_PENDING -> map[m.id] = DlProgress(done, total, "শুরু হচ্ছে…")
                            else -> map[m.id] = DlProgress(done, total, "নামানো হচ্ছে…")
                        }
                    }
                }
                progress.value = map
                if (!any) break
                delay(1000)
            }
        }
    }

    /** Copy a model file the user picked (e.g. downloaded with the browser). */
    fun import(uri: Uri, onDone: (Boolean) -> Unit) {
        scope.launch {
            val m = Models.byId("custom")!!
            val out = file(m)
            val ok = runCatching {
                val total = ctx.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
                importing.value = 0f
                ctx.contentResolver.openInputStream(uri)!!.use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(1 shl 20)
                        var copied = 0L
                        while (true) {
                            val r = input.read(buf)
                            if (r < 0) break
                            o.write(buf, 0, r)
                            copied += r
                            if (total > 0) importing.value = copied.toFloat() / total
                        }
                    }
                }
                out.length() > 50_000_000L
            }.getOrDefault(false)
            if (!ok) out.delete()
            importing.value = null
            tick.value++
            launch(Dispatchers.Main) { onDone(ok) }
        }
    }

    fun freeSpaceMb(): Long = (dir.usableSpace / 1_000_000L)
}
