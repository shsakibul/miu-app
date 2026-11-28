package com.shsakib.miu

import android.widget.Toast
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.alarm.Focuser
import com.shsakib.miu.brain.Action
import com.shsakib.miu.brain.Actions
import com.shsakib.miu.brain.ApiError
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.CloudBrain
import com.shsakib.miu.brain.Feel
import com.shsakib.miu.brain.Msg
import com.shsakib.miu.brain.Prompt
import com.shsakib.miu.brain.Rules
import com.shsakib.miu.brain.WebSearch
import com.shsakib.miu.brain.Weather
import com.shsakib.miu.ui.Act
import com.shsakib.miu.ui.MiuWidget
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
import java.time.LocalDate
import java.time.LocalDateTime

/** Puts ears, brain, mouth and memory together. */
class MiuController(private val app: MiuApp) {
    private val store get() = app.store
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val brain = CloudBrain()
    private var job: Job? = null
    private var feelJob: Job? = null
    private var pendingRemind: Pair<String, Boolean>? = null
    private var lastWasVoice = false

    val live = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    val feel = MutableStateFlow(Feel.NORMAL)
    val lastReply = MutableStateFlow("")
    /** Asks the screen to request a permission (e.g. contacts) — the Activity watches this. */
    val needPermission = MutableStateFlow<String?>(null)
    private var pendingImage: String? = null

    val act: StateFlow<Act> = combine(busy, app.voice.speaking, app.ear.listening, live) { bz, sp, li, lv ->
        when {
            li -> Act.LISTENING
            sp -> Act.TALKING
            bz && lv.isNullOrEmpty() -> Act.THINKING
            bz -> Act.TALKING
            else -> Act.IDLE
        }
    }.stateIn(scope, SharingStarted.Eagerly, Act.IDLE)

    fun hasKey() = store.value.settings.let { it.geminiKey.isNotBlank() || it.groqKey.isNotBlank() }

    fun setFeel(f: Feel, holdMs: Long = 9000) {
        feelJob?.cancel()
        feel.value = f
        if (f != Feel.NORMAL) feelJob = scope.launch {
            delay(holdMs)
            withTimeoutOrNull(60_000) { app.voice.speaking.first { !it } }
            delay(1500)
            feel.value = Feel.NORMAL
        }
    }

    fun listen() {
        app.voice.stop()
        if (busy.value) { job?.cancel(); busy.value = false; live.value = null }
        app.ear.start(
            onFinal = { send(it, viaVoice = true) },
            onError = { msg -> if (msg != null) toast(msg) },
        )
    }

    fun stop() {
        job?.cancel()
        app.ear.cancel()
        app.voice.stop()
        busy.value = false
        live.value = null
    }

    /** A photo (e.g. a book page) for Miu to look at. */
    fun sendImage(b64: String, text: String = "এই ছবিটা দেখে সহজ করে বুঝিয়ে দাও।") {
        pendingImage = b64
        send(text)
    }

    /** Long-press on Miu = a little pat on the head. */
    fun pet() {
        if (busy.value) return
        setFeel(listOf(Feel.LOVE, Feel.SHY, Feel.HAPPY).random(), 3500)
        val s = store.value.settings
        app.voice.stop()
        app.voice.speak(listOf("মিয়াও! আরও আদর করো।", "হিহি, সুড়সুড়ি লাগে!", "তোমাকে খুব ভালোবাসি!", "প্রররর… আরাম লাগছে!", "আমি তোমার পাশেই আছি।").random(), s.pitch, s.rate)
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
                setFeel(Feel.SAD)
                say(
                    if (e is ApiError && e.message == "NO_KEY") "আমার মাথা চালু করতে ‘আমি’ পেজে গিয়ে API কী বসিয়ে দাও। তবে রিমাইন্ডার, অ্যালার্ম, নোট আমি এখনই পারি!"
                    else "উফ, ${CloudBrain.friendly(e)}। আবার বলো তো?"
                )
            } finally {
                busy.value = false
                live.value = null
            }
            autoListen()
        }
    }

    private suspend fun handle(text: String) {
        val image = pendingImage
        pendingImage = null
        store.addChat("user", if (image != null) "[ছবি] $text" else text)
        val now = LocalDateTime.now()

        pendingRemind?.let { (title, alarm) ->
            BanglaTime.parse(text, now)?.let { at -> pendingRemind = null; createReminder(title, at, alarm, Rules.repeatOf(text)); return }
        }

        if (image == null) Rules.instant(text, store.value, now)?.let { setFeel(Feel.HAPPY, 4000); say(it); return }

        if (!hasKey()) { offline(text, now); return }

        var extra = ""
        if (Rules.wantsWeather(text)) {
            live.value = ""
            val s = store.value.settings
            Weather.get(s.lat, s.lon)?.let { extra = "Weather now: " + it.sentence(s.city) }
        }

        var hist = Prompt.history(store.value, now)
        if (image != null && hist.isNotEmpty()) hist = hist.dropLast(1) + hist.last().copy(imageB64 = image)
        val full = streamReply(Prompt.system(store.value, extra), hist)
        val visible = Actions.visible(full).trim()
        if (visible.isNotEmpty()) { store.addChat("miu", visible); lastReply.value = visible }

        val actions = Actions.parse(full)
        if (actions.isEmpty()) Rules.detect(text, now, strict = true)?.let { execute(it, text, now) }
        for (a in actions.take(3)) execute(a, text, now)
    }

    private suspend fun streamReply(system: String, history: List<Msg>): String {
        val s = store.value.settings
        var full = ""
        var spoken = 0
        var feelSet = false
        live.value = ""
        brain.stream(CloudBrain.Keys(s.geminiKey, s.groqKey, s.geminiModel), system, history).collect { d ->
            full += d
            if (!feelSet && full.length > 12) { feelSet = true; Actions.feel(full)?.let { setFeel(it) } }
            val vis = Actions.visible(full)
            live.value = vis
            val cut = lastBoundary(vis, spoken)
            if (cut > spoken) { app.voice.speak(vis.substring(spoken, cut), s.pitch, s.rate); spoken = cut }
        }
        if (!feelSet) Actions.feel(full)?.let { setFeel(it) }
        val vis = Actions.visible(full)
        if (vis.length > spoken) app.voice.speak(vis.substring(spoken), s.pitch, s.rate)
        return full
    }

    private fun lastBoundary(t: String, from: Int): Int {
        for (k in t.length - 1 downTo from) {
            val c = t[k]
            if (c == '।' || c == '?' || c == '!' || c == '\n' || (c == '.' && k + 1 < t.length && t[k + 1] == ' ')) return k + 1
        }
        if (from == 0 && t.length > 60) { val i = t.lastIndexOf(','); if (i > 25) return i + 1 }
        return -1
    }

    private suspend fun execute(a: Action, userText: String, now: LocalDateTime) {
        when (a) {
            is Action.Remind -> {
                val at = BanglaTime.parse(a.whenText, now) ?: BanglaTime.parse(userText, now)
                val title = a.title.ifBlank { Rules.title(userText) }
                val rep = Rules.repeatOf(a.whenText).takeIf { it != "none" } ?: Rules.repeatOf(userText)
                if (at == null) { pendingRemind = title to false; say("কখন মনে করিয়ে দেব বলো তো?") }
                else createReminder(title, at, false, rep)
            }
            is Action.Alarm -> {
                val at = BanglaTime.parse(a.whenText, now) ?: BanglaTime.parse(userText, now)
                val rep = Rules.repeatOf(a.whenText).takeIf { it != "none" } ?: Rules.repeatOf(userText)
                if (at == null) { pendingRemind = "অ্যালার্ম" to true; say("কয়টায় ডেকে দেব?") }
                else createReminder("অ্যালার্ম", at, true, rep)
            }
            is Action.Note -> { store.addNote(a.text); act("note::নোট: ${a.text}") }
            is Action.Task -> { store.addTask(a.text); act("task::কাজের তালিকায়: ${a.text}") }
            is Action.Done -> {
                val t = store.value.tasks.firstOrNull { !it.done && (it.text.contains(a.text) || a.text.contains(it.text)) }
                if (t != null) { store.toggleTask(t.id); act("done::শেষ: ${t.text}") }
            }
            is Action.Habit -> {
                val h = store.value.habits.firstOrNull { it.name.contains(a.name) || a.name.contains(it.name) }
                if (h != null) { store.toggleHabitToday(h.id, forceDone = true); act("habit::অভ্যাস: ${h.name} — আজ শেষ") }
                else { store.addHabit(a.name); store.value.habits.lastOrNull()?.let { store.toggleHabitToday(it.id, true) }; act("habit::নতুন অভ্যাস: ${a.name}") }
            }
            is Action.Countdown -> {
                val at = BanglaTime.parse(a.whenText, now) ?: BanglaTime.parse(userText, now)
                if (at != null) {
                    store.addCountdown(a.title, at.toLocalDate().toEpochDay())
                    val days = at.toLocalDate().toEpochDay() - LocalDate.now().toEpochDay()
                    act("countdown::কাউন্টডাউন: ${a.title} — আর ${com.shsakib.miu.brain.Bn.bn(days.toInt())} দিন")
                } else say("তারিখটা বলো তো, কবে?")
            }
            is Action.Focus -> { Focuser.start(app, a.minutes); act("focus::পড়ার টাইমার: ${com.shsakib.miu.brain.Bn.bn(a.minutes)} মিনিট") }
            is Action.Remember -> { store.addFact(a.text); act("memory::মনে রাখলাম: ${a.text}") }
            is Action.Search -> {
                live.value = ""
                val info = WebSearch.lookup(a.query)
                if (info == null) say("এখন খুঁজে পেলাম না। ইন্টারনেট চালু আছে তো?")
                else {
                    val h = Prompt.history(store.value) + Msg("model", "খুঁজে দেখছি…") + Msg("user", Prompt.searchFollowup(a.query, info))
                    val full = streamReply(Prompt.system(store.value), h)
                    Actions.visible(full).trim().takeIf { it.isNotEmpty() }?.let { store.addChat("miu", it); lastReply.value = it }
                }
            }
            is Action.Open -> {
                val name = com.shsakib.miu.phone.Phone.openApp(app, a.app)
                if (name != null) act("open::$name খোলা হলো") else say("ফোনে ${a.app} খুঁজে পেলাম না।")
            }
            is Action.Call -> contact(a.who) { who, num -> com.shsakib.miu.phone.Phone.dial(app, num); act("call::$who — কল করার জন্য প্রস্তুত") }
            is Action.WhatsApp -> contact(a.who) { who, num -> com.shsakib.miu.phone.Phone.whatsapp(app, num, a.text); act("chat::$who-কে WhatsApp: ${a.text}") }
            is Action.Play -> { com.shsakib.miu.phone.Phone.play(app, a.query); act("music::YouTube-এ: ${a.query}") }
            is Action.Torch -> {
                if (com.shsakib.miu.phone.Phone.torch(app, a.on)) act("torch::টর্চ ${if (a.on) "জ্বালানো হলো" else "বন্ধ"}")
                else say("টর্চটা চালু করতে পারলাম না।")
            }
            is Action.Volume -> { com.shsakib.miu.phone.Phone.volume(app, a.how); act("volume::আওয়াজ ঠিক করা হলো") }
            is Action.Expense -> { store.addExpense(a.amount, a.what); act("money::খরচ: ${com.shsakib.miu.brain.Bn.bn(a.amount)} টাকা — ${a.what}") }
            is Action.Birthday -> {
                val at = BanglaTime.parse(a.whenText, now) ?: BanglaTime.parse(userText, now)
                if (at == null) say("${a.who}-এর জন্মদিন কবে, তারিখটা বলো তো?")
                else {
                    val day = at.toLocalDate()
                    var on = day.atTime(9, 0); if (!on.isAfter(now)) on = on.plusYears(1)
                    var before = day.minusDays(1).atTime(21, 0); if (!before.isAfter(now)) before = before.plusYears(1)
                    Alarms.schedule(app, store.addReminder("আজ ${a.who}-এর জন্মদিন", BanglaTime.toMillis(on), false, kind = "birthday", repeat = "yearly"))
                    Alarms.schedule(app, store.addReminder("আগামীকাল ${a.who}-এর জন্মদিন", BanglaTime.toMillis(before), false, kind = "birthday", repeat = "yearly"))
                    act("cake::${a.who}-এর জন্মদিন: ${com.shsakib.miu.brain.Bn.bn(day.dayOfMonth)} ${com.shsakib.miu.brain.Bn.MONTHS[day.monthValue - 1]} (প্রতি বছর মনে করাব)")
                }
            }
        }
        MiuWidget.refresh(app)
    }

    private fun contact(who: String, then: (String, String) -> Unit) {
        if (!com.shsakib.miu.phone.Phone.hasContacts(app)) {
            needPermission.value = android.Manifest.permission.READ_CONTACTS
            say("নাম্বার খুঁজতে তোমার কন্ট্যাক্ট দেখার অনুমতি দাও, তারপর আবার বলো।")
            return
        }
        val hit = com.shsakib.miu.phone.Phone.findNumber(app, who)
        if (hit == null) say("কন্ট্যাক্টে ${who.substringBefore('/').trim()} নামে কাউকে পেলাম না।")
        else then(hit.first, hit.second)
    }

    private fun createReminder(title: String, at: LocalDateTime, alarm: Boolean, repeat: String = "none") {
        val r = store.addReminder(title, BanglaTime.toMillis(at), alarm, repeat = repeat)
        Alarms.schedule(app, r)
        val rep = when (repeat) { "daily" -> " (প্রতিদিন)"; "weekly" -> " (প্রতি সপ্তাহে)"; else -> "" }
        act((if (alarm) "alarm::অ্যালার্ম: " else "remind::রিমাইন্ডার: $title — ") + BanglaTime.say(at) + rep)
        val s = store.value.settings
        app.voice.speak("${if (repeat == "daily") "প্রতিদিন " else ""}${BanglaTime.sayAt(at)} সেট করে দিলাম।", s.pitch, s.rate)
        setFeel(Feel.HAPPY, 3000)
        MiuWidget.refresh(app)
    }

    private suspend fun offline(text: String, now: LocalDateTime) {
        val a = Rules.detect(text, now, strict = false)
        if (a != null) {
            when (a) {
                is Action.Remember -> {
                    val name = a.text.removePrefix("নাম: ")
                    store.setProfile(store.value.profile.copy(name = name))
                    setFeel(Feel.HAPPY); say("কী সুন্দর নাম, $name! মনে রাখলাম।")
                }
                is Action.Note -> { store.addNote(a.text); say("লিখে রাখলাম!") }
                is Action.Task -> { store.addTask(a.text); say("কাজের তালিকায় রাখলাম।") }
                is Action.Focus -> { execute(a, text, now); say("টাইমার চালু করলাম, মন দিয়ে পড়ো!") }
                else -> execute(a, text, now)
            }
            return
        }
        setFeel(Feel.SHY)
        say("আমার মাথা চালু করতে ‘আমি’ পেজে গিয়ে API কী বসিয়ে দাও। তবে রিমাইন্ডার, অ্যালার্ম, নোট আর টাইমার আমি এখনই পারি!")
    }

    fun say(text: String) {
        store.addChat("miu", text)
        lastReply.value = text
        val s = store.value.settings
        app.voice.speak(text, s.pitch, s.rate)
    }

    private fun act(text: String) = store.addChat("act", text)

    private suspend fun autoListen() {
        if (!lastWasVoice || !store.value.settings.autoListen) return
        delay(400)
        withTimeoutOrNull(60_000) { app.voice.speaking.first { !it } }
        delay(300)
        if (!busy.value && !app.ear.listening.value) listen()
    }

    suspend fun testKey(provider: String): String {
        val s = store.value.settings
        return brain.test(provider, CloudBrain.Keys(s.geminiKey, s.groqKey, s.geminiModel))
    }

    private fun toast(msg: String) = Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
}
