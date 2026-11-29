package com.shsakib.miu.brain

import com.shsakib.miu.data.Db
import java.time.LocalDateTime

sealed interface Action {
    data class Remind(val title: String, val whenText: String) : Action
    data class Alarm(val whenText: String) : Action
    data class Note(val text: String) : Action
    data class Task(val text: String) : Action
    data class Done(val text: String) : Action
    data class Habit(val name: String) : Action
    data class Countdown(val title: String, val whenText: String) : Action
    data class Focus(val minutes: Int) : Action
    data class Remember(val text: String) : Action
    data class Search(val query: String) : Action
    data class Open(val app: String) : Action
    data class Call(val who: String) : Action
    data class WhatsApp(val who: String, val text: String) : Action
    data class Play(val query: String) : Action
    data class Torch(val on: Boolean) : Action
    data class Volume(val how: String) : Action
    data class Expense(val amount: Int, val what: String) : Action
    data class Birthday(val who: String, val whenText: String) : Action
    data class Mood(val score: Int, val note: String) : Action
    data class Project(val client: String, val work: String, val whenText: String, val amount: Int) : Action
    data class Paid(val client: String, val amount: Int) : Action
}

enum class Feel { NORMAL, HAPPY, LOVE, SAD, ANGRY, SURPRISED, SHY, SLEEPY }

object Actions {
    private val TAG = Regex(
        "\\[\\[\\s*(REMIND|ALARM|NOTE|TASK|DONE|HABIT|COUNTDOWN|FOCUS|REMEMBER|SEARCH|OPEN|CALL|WHATSAPP|PLAY|TORCH|VOLUME|EXPENSE|BIRTHDAY|MOOD|PROJECT|PAID)\\s*\\|([^\\]\\n]*)(?:\\]\\]|$)",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )
    private val FEEL = Regex("^\\s*\\[\\s*(happy|love|sad|angry|surprised|shy|sleepy|normal)\\s*\\]\\s*", RegexOption.IGNORE_CASE)

    fun parse(full: String): List<Action> = TAG.findAll(full).mapNotNull { m ->
        val args = m.groupValues[2].split('|').map { it.trim() }
        val a0 = args.getOrElse(0) { "" }
        val a1 = args.getOrElse(1) { "" }
        when (m.groupValues[1].uppercase()) {
            "REMIND" -> Action.Remind(a0, a1)
            "ALARM" -> Action.Alarm(a0)
            "NOTE" -> a0.takeIf { it.isNotBlank() }?.let { Action.Note(it) }
            "TASK" -> a0.takeIf { it.isNotBlank() }?.let { Action.Task(it) }
            "DONE" -> Action.Done(a0)
            "HABIT" -> a0.takeIf { it.isNotBlank() }?.let { Action.Habit(it) }
            "COUNTDOWN" -> a0.takeIf { it.isNotBlank() }?.let { Action.Countdown(it, a1) }
            "FOCUS" -> Action.Focus(Bn.ascii(a0).filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 180) ?: 25)
            "REMEMBER" -> a0.takeIf { it.isNotBlank() }?.let { Action.Remember(it) }
            "SEARCH" -> a0.takeIf { it.isNotBlank() }?.let { Action.Search(it) }
            "OPEN" -> a0.takeIf { it.isNotBlank() }?.let { Action.Open(it) }
            "CALL" -> a0.takeIf { it.isNotBlank() }?.let { Action.Call(it) }
            "WHATSAPP" -> a0.takeIf { it.isNotBlank() }?.let { Action.WhatsApp(it, args.drop(1).joinToString("|")) }
            "PLAY" -> a0.takeIf { it.isNotBlank() }?.let { Action.Play(it) }
            "TORCH" -> Action.Torch(!Regex("off|বন্ধ|নিভ", RegexOption.IGNORE_CASE).containsMatchIn(a0))
            "VOLUME" -> Action.Volume(a0)
            "EXPENSE" -> Bn.ascii(a0).filter { it.isDigit() }.take(7).toIntOrNull()?.let { Action.Expense(it, a1.ifBlank { "খরচ" }) }
            "BIRTHDAY" -> a0.takeIf { it.isNotBlank() }?.let { Action.Birthday(it, a1) }
            "MOOD" -> Bn.ascii(a0).filter { it.isDigit() }.take(1).toIntOrNull()?.let { Action.Mood(it.coerceIn(1, 5), a1) }
            "PROJECT" -> a0.takeIf { it.isNotBlank() }?.let {
                Action.Project(it, a1, args.getOrElse(2) { "" }, Bn.ascii(args.getOrElse(3) { "" }).filter { c -> c.isDigit() }.take(8).toIntOrNull() ?: 0)
            }
            "PAID" -> a0.takeIf { it.isNotBlank() }?.let { Action.Paid(it, Bn.ascii(a1).filter { c -> c.isDigit() }.take(8).toIntOrNull() ?: 0) }
            else -> null
        }
    }.toList()

    fun feel(full: String): Feel? = FEEL.find(full)?.let { runCatching { Feel.valueOf(it.groupValues[1].uppercase()) }.getOrNull() }

    /** Text that is shown and spoken: no feeling tag, nothing after the first command. */
    fun visible(full: String): String {
        var s = full
        val i = s.indexOf("[[")
        if (i >= 0) s = s.substring(0, i)
        s = s.replace(FEEL, "")
        // While streaming, hide a half-written feeling tag like "[hap".
        if (s.trimStart().startsWith("[") && !s.contains("]") && s.length < 14) s = ""
        s = s.trimEnd('[', ' ', '\n')
        return s.replace("**", "").replace(Regex("(?m)^\\s*(Miu|মিউ)\\s*:\\s*"), "")
    }
}

/** Fast, exact answers and a no-AI fallback for the most important jobs. */
object Rules {
    private fun has(t: String, vararg words: String) = words.any { t.contains(Bn.nukta(it)) }

    private val REMIND_WORDS = arrayOf("মনে করিয়ে", "মনে করাবে", "মনে করাইও", "মনে করাবি", "মনে করিয়ো", "রিমাইন্ডার", "remind")
    private val ALARM_WORDS = arrayOf("অ্যালার্ম", "এলার্ম", "alarm", "ডেকে দিও", "ডেকে দিবে", "ডেকে দেবে", "ডেকে তুলো", "জাগিয়ে")

    fun repeatOf(text: String): String {
        val t = Bn.norm(text)
        return when {
            has(t, "প্রতিদিন", "প্রতি দিন", "রোজ", "প্রত্যেকদিন", "প্রত্যেক দিন", "প্রতি রাতে", "প্রতি সকালে", "প্রতি বিকেলে", "প্রতি সন্ধ্যায়", "every day", "daily") -> "daily"
            has(t, "প্রতি সপ্তাহে", "প্রতি শনিবার", "প্রতি রবিবার", "প্রতি সোমবার", "প্রতি মঙ্গলবার", "প্রতি বুধবার", "প্রতি বৃহস্পতিবার", "প্রতি শুক্রবার", "প্রত্যেক শুক্রবার", "weekly") -> "weekly"
            else -> "none"
        }
    }

    fun instant(text: String, db: Db, now: LocalDateTime): String? {
        val t = Bn.norm(text)
        if (has(t, "কয়টা বাজে", "কটা বাজে", "কয়টা বাজছে", "সময় কত", "টাইম কত")) {
            return "এখন ${BanglaTime.periodWord(now.hour)} ${BanglaTime.clock(now)} বাজে।"
        }
        if (has(t, "কে বানিয়েছে", "কে বানাইছে", "কে তৈরি করেছে", "কে তৈরি করছে", "কে বানাল", "তোমার মালিক", "তোমার নির্মাতা", "who made you", "who created you") && has(t, "তোমা", "মিউ", "you")) {
            return "আমাকে বানিয়েছে SH Studio-র মালিক সাকিব। সে নিজের হাতে আমাকে তৈরি করেছে, যেন আমি তোমাদের সাথে গল্প করতে পারি, পাশে থাকতে পারি।"
        }
        if (has(t, "কত তারিখ", "তারিখ কত", "কী বার", "কি বার", "কোন বার")) {
            return "আজ ${BanglaTime.nowLine(now).substringBeforeLast(",")}।"
        }
        if (has(t, "নামাজের সময়", "নামাযের সময়", "আজানের সময়", "আজান কখন", "নামাজ কখন", "ওয়াক্ত")) {
            val s = db.settings
            val (name, at) = Prayer.next(s.lat, s.lon, now)
            return "${s.city}-এ আজকের নামাজের সময়: ${Prayer.todayLine(s.lat, s.lon)}। পরের নামাজ $name, ${BanglaTime.clock(at)}-এ।"
        }
        if (has(t, "খরচ") && has(t, "কত", "হিসাব", "মোট") && !Regex("[0-9]").containsMatchIn(t)) {
            val now0 = java.time.LocalDate.now()
            val month = db.expenses.filter { BanglaTime.fromMillis(it.at).toLocalDate().let { d -> d.year == now0.year && d.monthValue == now0.monthValue } }
            val today = month.filter { BanglaTime.fromMillis(it.at).toLocalDate() == now0 }
            return "আজ খরচ ${Bn.bn(today.sumOf { it.amount })} টাকা, আর এই মাসে মোট ${Bn.bn(month.sumOf { it.amount })} টাকা।"
        }
        val ask = has(t, "কী কী", "কি কি", "বলো", "শোনাও", "দেখাও", "কয়টা", "আছে")
        val adding = has(t, "যোগ", "লিখে", "রাখো", "রাখ", "নতুন", "মনে করিয়ে")
        if (ask && !adding && has(t, "নোট")) {
            val n = db.notes.takeLast(5)
            return if (n.isEmpty()) "এখনো কোনো নোট নেই।" else "তোমার নোটগুলো: " + n.joinToString("। ") { it.text } + "।"
        }
        if (ask && !adding && has(t, "কাজের তালিকা", "কী কী কাজ", "কি কি কাজ", "টাস্ক")) {
            val k = db.tasks.filter { !it.done }
            return if (k.isEmpty()) "তালিকায় কোনো কাজ বাকি নেই, দারুণ!" else "বাকি কাজ ${Bn.bn(k.size)}টা: " + k.joinToString("। ") { it.text } + "।"
        }
        if (ask && !adding && has(t, "রিমাইন্ডার", "কী কী মনে করাবে", "কি কি মনে করাবে", "অ্যালার্ম কয়টা")) {
            val r = db.reminders.filter { !it.done && it.at > System.currentTimeMillis() && it.kind != "prayer" }.sortedBy { it.at }
            return if (r.isEmpty()) "এখন কোনো রিমাইন্ডার সেট করা নেই।" else r.take(5).joinToString("। ") { "${BanglaTime.say(it.at)} — ${it.title}" } + "।"
        }
        return null
    }

    /** Questions about facts, news, prices, scores… — worth a web search. */
    fun needsSearch(text: String): Boolean {
        val t = Bn.norm(text)
        if (t.length < 8) return false
        val q = has(t, "কে ", "কী ", "কি ", "কত", "কবে", "কোথায়", "কোন", "কেন", "কিভাবে", "কীভাবে", "?", "who", "what", "when", "where", "how")
        val fresh = has(t, "খবর", "আজকের", "সর্বশেষ", "এখন", "বর্তমান", "দাম", "স্কোর", "ম্যাচ", "খেলা", "ফলাফল", "রেজাল্ট", "নির্বাচন", "প্রেসিডেন্ট", "প্রধানমন্ত্রী", "রাজধানী", "জনসংখ্যা", "সার্চ", "গুগল", "খুঁজে", "তথ্য", "news", "price", "latest", "search")
        val personal = has(t, "আমার", "আমাকে", "তুমি", "তোমার", "তোমাকে", "মনে করিয়ে", "নোট", "অ্যালার্ম", "টাইমার")
        return fresh || (q && !personal && has(t, "সম্পর্কে", "মানে", "অর্থ", "ইতিহাস", "কোম্পানি", "দেশ", "শহর", "বিজ্ঞানী", "আবিষ্কার"))
    }

    /** "মনে আছে…?", "আগে বলেছিলাম…" — look in older chats. */
    fun wantsRecall(text: String) = has(Bn.norm(text), "মনে আছে", "মনে পড়ে", "আগে বলেছিলাম", "আগে বলছিলাম", "বলেছিলাম", "গতকাল", "সেদিন", "গত সপ্তাহে", "আগের দিন", "remember")

    fun wantsGoAway(text: String): Boolean {
        val t = Bn.norm(text).trim()
        return t.length < 30 && has(t, "চলে যাও", "চলে যা", "এখন যাও", "যাও তো", "লুকাও", "লুকিয়ে যাও", "বিদায়", "সরে যাও", "বন্ধ হও", "go away", "bye")
    }

    fun wantsWeather(text: String) = has(Bn.norm(text), "আবহাওয়া", "বৃষ্টি", "গরম", "ঠান্ডা", "শীত", "তাপমাত্রা", "রোদ", "ছাতা", "weather")

    /** Used when no AI key is set, or as a safety net when the AI forgot the command. */
    fun detect(text: String, now: LocalDateTime, strict: Boolean): Action? {
        val t = Bn.norm(text)
        val time = BanglaTime.parse(text, now)
        if (has(t, *ALARM_WORDS) && time != null) return Action.Alarm(text)
        if (has(t, *REMIND_WORDS)) return if (time != null || !strict) Action.Remind(title(text), text) else null
        if (strict) return null
        if (has(t, "টাইমার", "ফোকাস")) return Action.Focus(Bn.ascii(text).filter { it.isDigit() }.take(3).toIntOrNull()?.coerceIn(1, 180) ?: 25)
        if (has(t, "লিখে রাখ", "নোট কর", "নোট রাখ", "নোটে")) return Action.Note(strip(text, "লিখে রাখো", "লিখে রাখ", "নোট করো", "নোট কর", "নোট রাখো", "নোটে", "প্লিজ", "একটু"))
        if (has(t, "কাজের তালিকায়", "টাস্কে", "তালিকায় যোগ")) return Action.Task(strip(text, "কাজের তালিকায়", "টাস্কে", "তালিকায়", "যোগ করো", "যোগ কর", "রাখো", "প্লিজ"))
        Regex(Bn.nukta("আমার নাম\\s+([^\\s,।]+)")).find(Bn.nukta(text))?.let { return Action.Remember("নাম: ${it.groupValues[1]}") }
        return null
    }

    private fun strip(text: String, vararg words: String): String {
        var s = Bn.nukta(text)
        words.forEach { s = s.replace(Bn.nukta(it), " ") }
        return s.replace(Regex("[,।]+\\s*$"), "").replace(Regex("\\s+"), " ").trim().ifBlank { text }
    }

    /** Rough title from a sentence like "কাল সকাল ১০টায় স্কুল, মনে করিয়ে দিও". */
    fun title(text: String): String {
        var s = Bn.nukta(text)
        val drop = listOf(
            "(সাড়ে|সারে|পৌনে|সোয়া)?\\s*[০-৯\\d]{1,2}\\s*(টায়|টার|টাতে|টা|টে)(\\s*[০-৯\\d]{1,2}\\s*মিনিট)?",
            "[০-৯\\d]{1,2}\\s*[:.]\\s*[০-৯\\d]{2}",
            "[০-৯\\d]+\\s*(মিনিট|ঘণ্টা|ঘন্টা|দিন)\\s*(পরে|পর|বাদে)?",
            "প্রতিদিন|প্রত্যেকদিন|রোজ|প্রতি",
            "আগামীকাল|কালকে|পরশু|আজকে|আজ|(?<![\\u0980-\\u09FF])কাল",
            "ভোর(ে)?|সকাল(ে)?|দুপুর(ে)?|বিকাল(ে)?|বিকেল(ে)?|সন্ধ্যা(য়)?|রাত(ে)?",
            "মনে করিয়ে দিও|মনে করিয়ে দিবে|মনে করিয়ে দেবে|মনে করিয়ে দিস|মনে করিয়ো|মনে করাবে|মনে করিয়ে|রিমাইন্ডার( দাও| সেট করো)?",
            "আমাকে|প্লিজ|একটু|তো|যে|দিও|সেট করো|সেট কর",
        )
        drop.forEach { s = s.replace(Regex(Bn.nukta(it)), " ") }
        s = s.replace(Regex("[,।!?]+"), " ").replace(Regex("\\s+"), " ").trim()
        return s.ifBlank { "রিমাইন্ডার" }
    }
}
