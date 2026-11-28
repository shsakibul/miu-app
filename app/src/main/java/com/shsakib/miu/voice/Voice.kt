package com.shsakib.miu.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** Miu's mouth: Android text-to-speech in Bengali, spoken sentence by sentence. */
class Voice(ctx: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(ctx.applicationContext, this)
    private val pendingCount = AtomicInteger(0)
    private val queue = mutableListOf<Triple<String, Float, Float>>()
    private var n = 0

    @Volatile var ready = false; private set
    @Volatile var bengaliOk = false; private set
    val speaking = MutableStateFlow(false)
    var preferred: () -> String = { "" }

    data class VoiceInfo(val name: String, val label: String, val local: Boolean)

    /** All Bengali voices on the phone (Bangladesh and India). */
    fun voices(): List<VoiceInfo> = runCatching {
        tts.voices.orEmpty().filter { it.locale.language == "bn" || it.locale.language == "ben" }
            .sortedWith(compareBy({ it.isNetworkConnectionRequired }, { it.name }))
            .mapIndexed { i, v ->
                val region = if (v.locale.country.equals("IN", true)) "ভারত" else "বাংলাদেশ"
                VoiceInfo(v.name, "কণ্ঠ ${i + 1} · $region" + if (v.isNetworkConnectionRequired) " · অনলাইন" else "", !v.isNetworkConnectionRequired)
            }
    }.getOrDefault(emptyList())

    fun applyVoice(name: String) {
        if (!ready) return
        runCatching {
            val v = tts.voices?.firstOrNull { it.name == name }
            if (v != null) tts.voice = v
            else tts.voices?.filter { it.locale.language == "bn" && !it.isNetworkConnectionRequired }?.maxByOrNull { it.quality }?.let { tts.voice = it }
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val r = tts.setLanguage(Locale("bn", "BD"))
        bengaliOk = r >= TextToSpeech.LANG_AVAILABLE
        if (!bengaliOk) bengaliOk = tts.setLanguage(Locale("bn", "IN")) >= TextToSpeech.LANG_AVAILABLE
        ready = true
        applyVoice(preferred())
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { speaking.value = true }
            override fun onDone(id: String?) { if (pendingCount.decrementAndGet() <= 0) { pendingCount.set(0); speaking.value = false } }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { onDone(id) }
            override fun onError(id: String?, code: Int) { onDone(id) }
        })
        synchronized(queue) { queue.forEach { speak(it.first, it.second, it.third) }; queue.clear() }
    }

    fun speak(text: String, pitch: Float = 1.15f, rate: Float = 1.0f, alarm: Boolean = false) {
        val clean = clean(text)
        if (clean.isBlank()) return
        if (!ready) { synchronized(queue) { queue.add(Triple(clean, pitch, rate)) }; return }
        tts.setPitch(pitch)
        tts.setSpeechRate(rate)
        val params = Bundle()
        if (alarm) params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
        pendingCount.incrementAndGet()
        speaking.value = true
        tts.speak(clean, TextToSpeech.QUEUE_ADD, params, "miu${n++}")
    }

    fun stop() {
        runCatching { tts.stop() }
        pendingCount.set(0)
        speaking.value = false
    }

    companion object {
        fun clean(s: String): String = s
            .replace(Regex("[*#_`~>\\[\\]]"), " ")
            .replace(Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

/**
 * Miu's ears: Android speech recognizer in Bengali. Must be used from the main thread.
 * It keeps listening across short pauses and only finishes after ~2 seconds of silence
 * (or when the mic button is tapped), so Miu never cuts you off mid-sentence.
 */
class Ear(private val ctx: Context) {
    private var sr: SpeechRecognizer? = null
    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    private val acc = StringBuilder()
    private var onFinalCb: ((String) -> Unit)? = null
    private var onErrorCb: ((String?) -> Unit)? = null
    private var active = false
    private val finishRunnable = Runnable { finish() }

    val listening = MutableStateFlow(false)
    val partial = MutableStateFlow("")
    val level = MutableStateFlow(0f)

    fun available() = SpeechRecognizer.isRecognitionAvailable(ctx)

    fun start(onFinal: (String) -> Unit, onError: (String?) -> Unit) {
        com.shsakib.miu.wake.WakeService.instance?.releaseMic()
        if (!available()) { onError("এই ফোনে কথা শোনার সার্ভিস (Google) পাওয়া যায়নি"); return }
        acc.setLength(0)
        partial.value = ""
        onFinalCb = onFinal; onErrorCb = onError
        active = true
        listening.value = true
        listenOnce(first = true)
    }

    private fun joined(extra: String = "") = (acc.toString() + " " + extra).trim().replace(Regex("\\s+"), " ")

    private fun listenOnce(first: Boolean) {
        runCatching { sr?.destroy() }
        val rec = SpeechRecognizer.createSpeechRecognizer(ctx)
        sr = rec
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listening.value = true
                // After the first sentence, wait a little for more words before finishing.
                if (!first) { h.removeCallbacks(finishRunnable); h.postDelayed(finishRunnable, 2200) }
            }
            override fun onBeginningOfSpeech() { h.removeCallbacks(finishRunnable) }
            override fun onRmsChanged(rmsdB: Float) { level.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { level.value = 0f }
            override fun onError(error: Int) {
                if (!active || sr !== rec) return
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_CLIENT,
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> finish()
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> finish("মাইক্রোফোনের অনুমতি দাও")
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        finish("কথা বুঝতে ইন্টারনেট লাগছে, অথবা Google-এর অফলাইন বাংলা ভাষা নামাও")
                    else -> finish()
                }
            }
            override fun onResults(results: Bundle?) {
                if (!active || sr !== rec) return
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) { acc.append(' ').append(text) }
                partial.value = joined()
                if (acc.isBlank()) { finish(); return }
                listenOnce(first = false) // keep the ear open for the rest of the sentence
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { partial.value = joined(it) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
        }
        runCatching { rec.startListening(intent) }.onFailure { finish() }
    }

    private fun finish(err: String? = null) {
        if (!active) return
        active = false
        h.removeCallbacks(finishRunnable)
        runCatching { sr?.cancel(); sr?.destroy() }
        sr = null
        listening.value = false
        level.value = 0f
        val text = joined()
        partial.value = ""
        if (text.isNotEmpty()) onFinalCb?.invoke(text) else onErrorCb?.invoke(err)
    }

    /** Tap the mic again = "I'm done talking": send what was heard so far. */
    fun stop() { if (active) finish() else listening.value = false }

    /** Throw away what was heard (e.g. when the user presses ✕). */
    fun cancel() {
        acc.setLength(0); active = false; h.removeCallbacks(finishRunnable)
        runCatching { sr?.cancel(); sr?.destroy() }; sr = null
        listening.value = false; partial.value = ""; level.value = 0f
    }
}
