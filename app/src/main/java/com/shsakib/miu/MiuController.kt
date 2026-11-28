package com.shsakib.miu

import android.widget.Toast
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.brain.Action
import com.shsakib.miu.brain.Actions
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.BrainState
import com.shsakib.miu.brain.Prompt
import com.shsakib.miu.brain.Rules
import com.shsakib.miu.brain.WebSearch
import com.shsakib.miu.ui.Mood
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime

/** Puts ears, brain, mouth and memory together. */
class MiuController(private val app: MiuApp) {
    private val store get() = app.store
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var pendingRemind: Pair<String, Boolean>? = null
    private var needReset = true
    private var lastWasVoice = false

    val live = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    private val happy = MutableStateFlow(false)

    val mood: StateFlow<Mood> = combine(app.brain.state, busy, app.voice.speaking, app.ear.listening, happy) { b, bz, sp, li, ha ->
        when {
            li -> Mood.LISTENING
            sp -> Mood.TALKING
            bz -> Mood.THINKING
            ha -> Mood.HAPPY
            b is BrainState.Loading -> Mood.SLEEPY
            else -> Mood.IDLE
        }
    }.stateIn(scope, SharingStarted.Eagerly, Mood.IDLE)

    init {
        // When a model download finishes, wake the brain automatically.
        scope.launch { app.models.tick.collect { bootBrain() } }
    }

    /** Load the chosen model in the background (if it is downloaded). */
    fun bootBrain(force: Boolean = false) = scope.launch {
        val s = store.value.settings
        val path = app.models.activePath(s.modelId)
        if (path == null) {
            if (app.brain.ready) app.brain.release()
            app.brain.state.value = BrainState.NoModel
            return@launch
        }
        if (!force && app.brain.path == path && app.brain.ready) return@launch
        if (app.brain.state.value is BrainState.Loading) return@launch
        app.brain.load(path, s.useGpu)
        needReset = true
    }

    fun resetConversation() { needReset = true }

    fun listen() {
        app.voice.stop()
        if (busy.value) stop()
        app.ear.start(
            onFinal = { send(it, viaVoice = true) },
            onError = { msg -> if (msg != null) toast(msg) },
        )
    }

    fun stop() {
        job?.cancel()
        scope.launch { app.brain.cancel() }
        app.voice.stop()
        busy.value = false
        live.value = null
    }

    fun send(raw: String, viaVoice: Boolean = false) {
        val text = raw.trim()
        if (text.isEmpty()) return
        if (busy.value) stop()
        app.voice.stop()
        lastWasVoice = viaVoice
        job = scope.launch {
            busy.value = true
            try {
                handle(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                needReset = true
                say("উফ, মাথাটা একটু গুলিয়ে গেল। আবার বলো তো? (${e.message?.take(60) ?: "error"})")
            } finally {
                busy.value = false
                live.value = null
            }
            autoListen()
        }
    }

    private suspend fun handle(text: String) {
        store.addChat("user", text)
        val now = LocalDateTime.now()

        // Answering "কখন?" for a reminder we couldn't time earlier.
        pendingRemind?.let { (title, alarm) ->
            BanglaTime.parse(text, now)?.let { at -> pendingRemind = null; createReminder(title, at, alarm); return }
        }

        Rules.instant(text, store.value, now)?.let { say(it); return }

        if (!app.brain.ready) { offline(text, now); return }

        if (needReset || !app.brain.hasConversation() || app.brain.turns >= 16) {
            app.brain.newConversation(Prompt.system(store.value))
            needReset = false
        }

        val full = try {
            streamReply(Prompt.wrapUser(text, now))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // GPU sometimes fails only at the first reply: fall back to CPU once.
            if (app.brain.gpu) {
                live.value = "একটু ধীরে চিন্তা করছি…"
                app.brain.path?.let { app.brain.load(it, false) }
                app.brain.newConversation(Prompt.system(store.value))
                streamReply(Prompt.wrapUser(text, now))
            } else throw e
        }

        val visible = Actions.visible(full).trim()
        if (visible.isNotEmpty()) store.addChat("miu", visible)

        val actions = Actions.parse(full)
        if (actions.isEmpty()) Rules.detect(text, now, strict = true)?.let { execute(it, text, now) }
        for (a in actions.take(3)) execute(a, text, now)
        if (actions.none { it is Action.Search }) pulseHappy()
    }

    private suspend fun streamReply(msg: String): String {
        val s = store.value.settings
        var full = ""
        var spoken = 0
        live.value = ""
        app.brain.stream(msg).collect { d ->
            full += d
            val vis = Actions.visible(full)
            live.value = vis
            val cut = lastBoundary(vis, spoken)
            if (cut > spoken) { app.voice.speak(vis.substring(spoken, cut), s.pitch, s.rate); spoken = cut }
        }
        val vis = Actions.visible(full)
        if (vis.length > spoken) app.voice.speak(vis.substring(spoken), s.pitch, s.rate)
        return full
    }

    private fun lastBoundary(t: String, from: Int): Int {
        for (k in t.length - 1 downTo from) {
            val c = t[k]
            if (c == '।' || c == '?' || c == '!' || c == '\n' || (c == '.' && k + 1 < t.length && t[k + 1] == ' ')) return k + 1
        }
        // Speak a long first phrase early at a comma, so Miu starts talking sooner.
        if (from == 0 && t.length > 60) { val i = t.lastIndexOf(','); if (i > 25) return i + 1 }
        return -1
    }

    private suspend fun execute(a: Action, userText: String, now: LocalDateTime) {
        when (a) {
            is Action.Remind -> {
                val at = BanglaTime.parse(a.whenText, now) ?: BanglaTime.parse(userText, now)
                val title = a.title.ifBlank { Rules.title(userText) }
                if (at == null) { pendingRemind = title to false; say("কখন মনে করিয়ে দেব বলো তো?") }
                else createReminder(title, at, false)
            }
            is Action.Alarm -> {
                val at = BanglaTime.parse(a.whenText, now) ?: BanglaTime.parse(userText, now)
                if (at == null) { pendingRemind = "অ্যালার্ম" to true; say("কয়টায় ডেকে দেব?") }
                else createReminder("অ্যালার্ম", at, true)
            }
            is Action.Note -> { store.addNote(a.text); act("📝 নোট: ${a.text}") }
            is Action.Task -> { store.addTask(a.text); act("✅ কাজের তালিকায়: ${a.text}") }
            is Action.Done -> {
                val t = store.value.tasks.firstOrNull { !it.done && (it.text.contains(a.text) || a.text.contains(it.text)) }
                if (t != null) { store.toggleTask(t.id); act("✔ শেষ: ${t.text}") }
            }
            is Action.Remember -> { store.addFact(a.text); act("💭 মনে রাখলাম: ${a.text}") }
            is Action.Search -> {
                live.value = "খুঁজে দেখছি…"
                val info = WebSearch.lookup(a.query)
                if (info == null) say("এখন খুঁজে পেলাম না। ইন্টারনেট চালু আছে তো?")
                else {
                    val full = streamReply(Prompt.searchFollowup(a.query, info))
                    Actions.visible(full).trim().takeIf { it.isNotEmpty() }?.let { store.addChat("miu", it) }
                    pulseHappy()
                }
            }
        }
    }

    private fun createReminder(title: String, at: LocalDateTime, alarm: Boolean) {
        val r = store.addReminder(title, BanglaTime.toMillis(at), alarm)
        Alarms.schedule(app, r)
        act((if (alarm) "⏰ অ্যালার্ম: " else "🔔 রিমাইন্ডার: ") + (if (alarm) "" else "$title — ") + BanglaTime.say(at))
        val s = store.value.settings
        app.voice.speak("${BanglaTime.sayAt(at)} সেট করে দিলাম।", s.pitch, s.rate)
        pulseHappy()
        needReset = true
    }

    private suspend fun offline(text: String, now: LocalDateTime) {
        val a = Rules.detect(text, now, strict = false)
        if (a != null) {
            when (a) {
                is Action.Remember -> {
                    val name = a.text.removePrefix("নাম: ")
                    store.setProfile(store.value.profile.copy(name = name))
                    say("কী সুন্দর নাম, $name! মনে রাখলাম।")
                }
                is Action.Note -> { store.addNote(a.text); say("লিখে রাখলাম!") }
                is Action.Task -> { store.addTask(a.text); say("কাজের তালিকায় রাখলাম।") }
                else -> execute(a, text, now)
            }
            return
        }
        val st = app.brain.state.value
        say(
            when (st) {
                is BrainState.Loading -> "একটু দাঁড়াও, আমি ঘুম থেকে উঠছি… কয়েক সেকেন্ড পর আবার বলো।"
                is BrainState.Error -> "আমার মাথা চালু হতে পারছে না। সেটিংসে গিয়ে অন্য মডেল বা CPU চালু করে দেখো।"
                else -> "আমার মাথাটা (AI মডেল) এখনো নামানো হয়নি। সেটিংসে গিয়ে একবার নামিয়ে নাও, তাহলে মন খুলে গল্প করতে পারব! তবে রিমাইন্ডার, অ্যালার্ম আর নোট এখনই পারি।"
            }
        )
    }

    private fun say(text: String) {
        store.addChat("miu", text)
        val s = store.value.settings
        app.voice.speak(text, s.pitch, s.rate)
        pulseHappy()
    }

    private fun act(text: String) = store.addChat("act", text)

    private fun pulseHappy() {
        scope.launch { happy.value = true; delay(1800); happy.value = false }
    }

    private suspend fun autoListen() {
        if (!lastWasVoice || !store.value.settings.autoListen) return
        delay(400)
        withTimeoutOrNull(60_000) { app.voice.speaking.first { !it } }
        delay(300)
        if (!busy.value && !app.ear.listening.value) listen()
    }

    private fun toast(msg: String) = Toast.makeText(app, msg, Toast.LENGTH_LONG).show()

}
