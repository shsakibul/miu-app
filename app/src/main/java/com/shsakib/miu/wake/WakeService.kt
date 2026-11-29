package com.shsakib.miu.wake

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.shsakib.miu.MiuApp
import com.shsakib.miu.R
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.brain.Feel
import com.shsakib.miu.ui.Act
import com.shsakib.miu.ui.CatSurface
import com.shsakib.miu.ui.MainActivity
import com.shsakib.miu.data.look
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps a small ear open for "শোনো মিউ" even when the app is closed.
 * When it hears the wake word, Miu pops up over any screen and takes the job.
 */
class WakeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sr: SpeechRecognizer? = null
    private var holding = false
    private var backoffUntil = 0L
    private var woke = false
    private var overlay: Overlay? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "মিউ শুনছে", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 11, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 12, Intent(this, WakeService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat_miu)
            .setContentTitle("মিউ শুনছে")
            .setContentText("“শোনো মিউ” বললেই চলে আসবে")
            .setOngoing(true).setContentIntent(open)
            .addAction(0, "বন্ধ করো", stop)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(NID, n)
        } catch (e: Exception) {
            stopSelf(); return
        }
        overlay = Overlay(this)
        scope.launch { loop() }
        scope.launch {
            val app = MiuApp.get(this@WakeService)
            app.miu.goAway.collect { stamp ->
                if (stamp == 0L) return@collect
                delay(400)
                withTimeoutOrNull(8000) { app.voice.speaking.first { !it } }
                overlay?.hide()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            MiuApp.get(this).store.setSettings { it.copy(wakeEnabled = false) }
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_POPUP) scope.launch { onWake("") }
        return START_STICKY
    }

    override fun onDestroy() {
        releaseMic()
        overlay?.hide()
        scope.cancel()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private suspend fun loop() {
        val app = MiuApp.get(this)
        while (scope.isActive) {
            delay(350)
            val miuBusy = app.ear.listening.value || app.miu.busy.value || app.voice.speaking.value
            if (miuBusy || holding || System.currentTimeMillis() < backoffUntil) { if (miuBusy || holding) releaseMic(); continue }
            if (sr == null) startEar()
        }
    }

    fun releaseMic() {
        runCatching { sr?.cancel(); sr?.destroy() }
        sr = null
    }

    private fun startEar() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { backoffUntil = System.currentTimeMillis() + 30_000; return }
        val rec = SpeechRecognizer.createSpeechRecognizer(this)
        sr = rec
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                val txt = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (!woke && isWake(txt)) {
                    woke = true
                    MiuApp.get(this@WakeService).miu.lastReply.value = ""
                    overlay?.show(); overlay?.listeningNow()
                }
            }
            override fun onError(error: Int) {
                if (sr === rec) releaseMic()
                if (woke) { woke = false; scope.launch { onWake("") }; return }
                backoffUntil = System.currentTimeMillis() + when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 150L
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1500L
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> 8000L
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> 60_000L
                    else -> 1000L
                }
            }
            override fun onResults(results: Bundle?) {
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (sr === rec) releaseMic()
                val hit = list.firstOrNull { isWake(it) }
                val wasWoke = woke
                woke = false
                if (hit != null) scope.launch { onWake(stripWake(hit)) }
                else if (wasWoke) scope.launch { onWake("") }
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { rec.startListening(i) }.onFailure { releaseMic(); backoffUntil = System.currentTimeMillis() + 3000 }
    }

    private suspend fun onWake(rest: String) {
        val app = MiuApp.get(this)
        holding = true
        releaseMic()
        app.miu.lastReply.value = ""
        overlay?.show(); overlay?.listeningNow()
        try {
            if (rest.split(' ').count { it.isNotBlank() } >= 2) {
                app.miu.send(rest, viaVoice = true)
            } else {
                app.miu.setFeel(Feel.HAPPY, 2500)
                val s = app.store.value.settings
                val call = app.store.value.profile.let { it.callMe.ifBlank { it.name } }
                app.voice.speak(if (call.isBlank()) "হ্যাঁ, বলো!" else "হ্যাঁ $call, বলো!", s.pitch, s.rate)
                delay(300)
                withTimeoutOrNull(8000) { app.voice.speaking.first { !it } }
                app.miu.listen()
            }
            // wait until Miu is done (listening → thinking → talking)
            delay(1200)
            withTimeoutOrNull(120_000) {
                combine(app.ear.listening, app.miu.busy, app.voice.speaking) { a, b, c -> a || b || c }.first { !it }
            }
            delay(2500)
            withTimeoutOrNull(60_000) {
                combine(app.ear.listening, app.miu.busy, app.voice.speaking) { a, b, c -> a || b || c }.first { !it }
            }
        } finally {
            holding = false   // Miu stays on screen until told "চলে যাও" or swiped away
        }
    }

    companion object {
        private const val CH = "miu_wake"
        private const val NID = 4242
        private const val ACTION_STOP = "com.shsakib.miu.WAKE_STOP"
        const val ACTION_POPUP = "com.shsakib.miu.WAKE_POPUP"
        @Volatile var instance: WakeService? = null

        private val WAKE = Regex("(মি[উঊও]|মিয়ু|মিয়াও|মিয়ো|মিউকে|miu|mew|meow|miyu|myu|mio)")

        fun isWake(text: String): Boolean = WAKE.containsMatchIn(Bn.norm(text))

        fun stripWake(text: String): String {
            val t = Bn.nukta(text)
            val m = WAKE.find(Bn.norm(t)) ?: return ""
            var rest = t.substring((m.range.last + 1).coerceAtMost(t.length))
            rest = rest.replace(Regex("^[\\s,।!?]+"), "")
            return rest.trim()
        }

        fun start(ctx: Context) {
            runCatching {
                val i = Intent(ctx, WakeService::class.java)
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
            }
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, WakeService::class.java)) }
    }
}

/** The floating Miu that appears over other apps. */
class Overlay(private val ctx: Context) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var root: LinearLayout? = null
    private var cat: CatSurface? = null
    private var bubble: TextView? = null
    private var job: Job? = null
    private var hideJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        hideJob?.cancel()
        if (root != null) return
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(ctx)) return
        val app = MiuApp.get(ctx)
        val c = CatSurface(ctx).apply { body = false; look = app.store.value.settings.look() }
        val b = TextView(ctx).apply {
            setTextColor(0xFFF2F5FF.toInt()); textSize = 15f; maxWidth = dp(260)
            typeface = runCatching { android.graphics.Typeface.createFromAsset(ctx.assets, "fonts/NotoSansBengali.ttf") }.getOrNull()
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0xEE121933.toInt()); setStroke(dp(1), 0x336FF3FF) }
            visibility = View.GONE
        }
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(c, LinearLayout.LayoutParams(dp(150), dp(108)))
        }
        c.setOnClickListener { app.miu.listen() }
        c.setOnLongClickListener { hide(); true }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM or Gravity.END; x = dp(12); y = dp(110) }
        // drag to move
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        c.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - sx).toInt(); val dy = (e.rawY - sy).toInt()
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(8)) moved = true
                    if (moved) { lp.x = ox - dx; lp.y = oy - dy; runCatching { wm.updateViewLayout(r, lp) } }
                }
            }
            if (moved && e.action == MotionEvent.ACTION_UP) {
                moved = false
                // swiped off the bottom or the side → go away
                if (lp.y < -dp(24) || lp.x < -dp(50)) hide()
                true
            } else { v.onTouchEvent(e); true }
        }
        runCatching { wm.addView(r, lp) }.onFailure { return }
        root = r; cat = c; bubble = b
        job = scope.launch {
            combine(app.miu.feel, app.miu.act, app.miu.live, app.ear.partial, app.miu.lastReply) { f, a, l, heard, last ->
                arrayOf<Any?>(f, a, l, heard, last)
            }.collect { arr ->
                val f = arr[0] as Feel; val a = arr[1] as Act; val l = arr[2] as String?; val heard = arr[3] as String; val last = arr[4] as String
                cat?.feel = f; cat?.act = a; cat?.level = app.ear.level.value
                val text = when {
                    a == Act.LISTENING -> if (heard.isBlank()) "শুনছি…" else "“$heard”"
                    a == Act.THINKING -> "ভাবছি…"
                    !l.isNullOrBlank() -> l
                    else -> last
                }
                bubble?.text = text
                bubble?.visibility = if (text.isBlank()) View.GONE else View.VISIBLE
            }
        }
    }

    /** Shown the instant the wake word is heard, before Miu's own ears take over. */
    fun listeningNow() {
        cat?.act = Act.LISTENING; cat?.feel = Feel.HAPPY
        bubble?.text = "হ্যাঁ, বলো…"; bubble?.visibility = View.VISIBLE
    }

    fun hideSoon() {
        hideJob?.cancel()
        hideJob = scope.launch { delay(5000); hide() }
    }

    fun hide() {
        job?.cancel(); job = null
        root?.let { runCatching { wm.removeView(it) } }
        root = null; cat = null; bubble = null
    }

}
