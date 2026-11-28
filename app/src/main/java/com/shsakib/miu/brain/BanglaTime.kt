package com.shsakib.miu.brain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Bengali digit / text helpers. */
object Bn {
    private const val DIG = "০১২৩৪৫৬৭৮৯"

    fun ascii(s: String): String = buildString {
        for (c in s) {
            val i = DIG.indexOf(c)
            append(if (i >= 0) '0' + i else c)
        }
    }

    fun bn(s: String): String = buildString { for (c in s) append(if (c in '0'..'9') DIG[c - '0'] else c) }
    fun bn(n: Int): String = bn(n.toString())

    /** Unify the two ways of writing য়/ড়/ঢ় and make digits ASCII. */
    fun nukta(s: String): String = s
        .replace("য়", "য়")
        .replace("ড়", "ড়")
        .replace("ঢ়", "ঢ়")

    fun norm(s: String): String = nukta(ascii(s)).lowercase()

    val WEEK = mapOf(
        DayOfWeek.SATURDAY to "শনিবার", DayOfWeek.SUNDAY to "রবিবার", DayOfWeek.MONDAY to "সোমবার",
        DayOfWeek.TUESDAY to "মঙ্গলবার", DayOfWeek.WEDNESDAY to "বুধবার", DayOfWeek.THURSDAY to "বৃহস্পতিবার",
        DayOfWeek.FRIDAY to "শুক্রবার",
    )
    val MONTHS = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর",
    ).map { nukta(it) }
}

/**
 * Understands everyday Bengali time phrases:
 * "কাল সকাল ১০টায়", "সাড়ে ৯টায়", "পৌনে ৮টা", "৩০ মিনিট পর", "২ ঘণ্টা পরে",
 * "পরশু বিকেল ৪টায়", "শুক্রবার রাত ৯টা", "২৫ ডিসেম্বর সকাল ৮টা", "১০:৩০", "7 pm".
 */
object BanglaTime {
    private const val B = "(?<![\\u0980-\\u09FF])" // not preceded by a Bengali letter

    private val NUMS = linkedMapOf(
        "পঁয়তাল্লিশ" to 45, "পঞ্চাশ" to 50, "চল্লিশ" to 40, "পঁচিশ" to 25, "ত্রিশ" to 30, "বিশ" to 20,
        "পনেরো" to 15, "পনের" to 15, "এগারো" to 11, "এগার" to 11, "বারো" to 12, "দশ" to 10,
        "নয়" to 9, "আট" to 8, "সাত" to 7, "ছয়" to 6, "ছ" to 6, "পাঁচ" to 5, "চার" to 4, "তিন" to 3,
        "দুই" to 2, "দু" to 2, "এক" to 1,
    ).mapKeys { Bn.nukta(it.key) }

    private val NUM = "(\\d{1,2}|" + NUMS.keys.joinToString("|") + ")"

    private fun rx(p: String) = Regex(Bn.nukta(p))

    private val CLOCK = rx("(সাড়ে|সারে|পৌনে|সোয়া)?\\s*$NUM\\s*(?:টায়|টার|টাতে|টা|টে)(?:\\s*(?:বেজে\\s*)?(\\d{1,2})\\s*(?:মিনিট)?)?")
    private val COLON = Regex("(\\d{1,2})\\s*[:.]\\s*(\\d{2})")
    private val AMPM = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m|p\\.m)")
    private val REL = rx("$NUM\\s*(মিনিট|ঘণ্টা|ঘন্টা|দিন|সপ্তাহ)")
    private val REL_AFTER = rx("(পর|পরে|বাদে|পরেই|later|after)")
    private val DATE_M = rx("(\\d{1,2})\\s*(?:তারিখ\\S*)?\\s*(" + Bn.MONTHS.joinToString("|") + ")")
    private val DATE_D = rx("(\\d{1,2})\\s*তারিখ")

    private enum class P { DAWN, MORNING, NOON, AFTERNOON, EVENING, NIGHT }

    private fun num(s: String): Int = s.toIntOrNull() ?: NUMS[s] ?: 0

    fun parse(raw: String, now: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
        val t = Bn.norm(raw)
        val hasClock = CLOCK.containsMatchIn(t) || COLON.containsMatchIn(t) || AMPM.containsMatchIn(t) ||
            t.contains(Bn.nukta("দেড়টা")) || t.contains(Bn.nukta("আড়াইটা"))

        // 1) Relative: "৩০ মিনিট পর", "দেড় ঘণ্টা পরে"
        var relDays = 0L
        if (REL_AFTER.containsMatchIn(t)) {
            var mins = 0L
            for (m in REL.findAll(t)) {
                val n = num(m.groupValues[1]).toLong()
                when {
                    m.groupValues[2].startsWith("মিনিট") -> mins += n
                    m.groupValues[2].startsWith("ঘ") -> mins += n * 60
                    m.groupValues[2] == "দিন" -> relDays += n
                    else -> relDays += n * 7
                }
            }
            if (rx("(আধা|আধ)\\s*ঘণ্টা|আধা\\s*ঘন্টা").containsMatchIn(t)) mins += 30
            if (rx("দেড়\\s*ঘ").containsMatchIn(t)) mins += 90
            if (rx("আড়াই\\s*ঘ").containsMatchIn(t)) mins += 150
            if (!hasClock && (mins > 0 || relDays > 0)) {
                return now.plusMinutes(mins).plusDays(relDays).withSecond(0).withNano(0)
            }
        }

        // 2) Which day
        var dayOffset: Int? = if (relDays > 0) relDays.toInt() else null
        var date: LocalDate? = null
        var weekday = false
        if (dayOffset == null) {
            when {
                rx("${B}পরশু").containsMatchIn(t) -> dayOffset = 2
                rx("${B}(আগামীকাল|আগামী কাল|কালকে|কাল)").containsMatchIn(t) && !t.contains("গতকাল") -> dayOffset = 1
                rx("${B}(আজ|আজকে|tonight|today)").containsMatchIn(t) -> dayOffset = 0
                t.contains("tomorrow") -> dayOffset = 1
            }
        }
        if (dayOffset == null) {
            for ((dow, name) in Bn.WEEK) {
                val short = name.removeSuffix("বার")
                if (t.contains(name) || (short.length > 2 && t.contains(short + "বার")) ||
                    (dow == DayOfWeek.SUNDAY && t.contains("রোববার"))
                ) {
                    var d = (dow.value - now.dayOfWeek.value + 7) % 7
                    if (d == 0 && t.contains("আগামী")) d = 7
                    dayOffset = d; weekday = true
                    break
                }
            }
        }
        DATE_M.find(t)?.let { m ->
            val day = m.groupValues[1].toInt()
            val month = Bn.MONTHS.indexOf(m.groupValues[2]) + 1
            runCatching {
                var d = LocalDate.of(now.year, month, day)
                if (d.isBefore(now.toLocalDate())) d = d.plusYears(1)
                date = d
            }
        }
        if (date == null) DATE_D.find(t)?.let { m ->
            runCatching {
                var d = now.toLocalDate().withDayOfMonth(m.groupValues[1].toInt())
                if (d.isBefore(now.toLocalDate())) d = d.plusMonths(1)
                date = d
            }
        }

        // 3) Part of day
        val period = when {
            t.contains("ভোর") -> P.DAWN
            t.contains("সকাল") || t.contains("morning") -> P.MORNING
            t.contains("দুপুর") || t.contains("noon") -> P.NOON
            t.contains("বিকাল") || t.contains("বিকেল") || t.contains("afternoon") -> P.AFTERNOON
            t.contains("সন্ধ্যা") || t.contains("সন্ধা") || t.contains("সন্ধে") || t.contains("evening") -> P.EVENING
            t.contains("রাত") || t.contains("night") -> P.NIGHT
            else -> null
        }

        // 4) Clock time
        var hour: Int? = null
        var minute = 0
        var ampm: String? = null
        val cm = CLOCK.find(t)
        if (t.contains(Bn.nukta("দেড়টা"))) { hour = 1; minute = 30 }
        else if (t.contains(Bn.nukta("আড়াইটা"))) { hour = 2; minute = 30 }
        else if (cm != null) {
            var h = num(cm.groupValues[2])
            var mi = cm.groupValues[3].toIntOrNull() ?: 0
            when (Bn.nukta(cm.groupValues[1])) {
                Bn.nukta("সাড়ে"), "সারে" -> mi = 30
                Bn.nukta("সোয়া") -> mi = 15
                "পৌনে" -> { h -= 1; mi = 45; if (h == 0) h = 12 }
            }
            hour = h; minute = mi
        } else {
            AMPM.find(t)?.let { hour = it.groupValues[1].toInt(); minute = it.groupValues[2].toIntOrNull() ?: 0; ampm = it.groupValues[3] }
                ?: COLON.find(t)?.let { hour = it.groupValues[1].toInt(); minute = it.groupValues[2].toInt() }
        }
        if (hour == null && period == null && date == null && dayOffset == null) return null
        if (minute !in 0..59) minute = 0

        val baseDate = date ?: now.toLocalDate().plusDays((dayOffset ?: 0).toLong())
        val dayGiven = date != null || dayOffset != null
        var extraDay = 0L
        val h24: Int
        val hr = hour
        val ap = ampm
        if (hr != null) {
            if (hr !in 0..23) return null
            h24 = when {
                ap != null -> if (ap.startsWith("p")) (if (hr < 12) hr + 12 else hr) else (if (hr == 12) 0 else hr)
                hr > 12 || hr == 0 -> hr
                period != null -> when (period) {
                    P.DAWN, P.MORNING -> if (hr == 12) 0 else hr
                    P.NOON -> if (hr in 1..5) hr + 12 else hr
                    P.AFTERNOON, P.EVENING -> if (hr < 12) hr + 12 else hr
                    P.NIGHT -> when {
                        hr == 12 -> { extraDay = 1; 0 }
                        hr in 1..4 -> { if (dayGiven) extraDay = 1; hr }
                        else -> hr + 12
                    }
                }
                dayGiven -> if (hr in 1..6) hr + 12 else hr
                else -> {
                    // Ambiguous ("৩টায়"): pick the next time it will happen.
                    val am = if (hr == 12) 12 else hr
                    val pm = if (hr == 12) 0 else hr + 12
                    val first = if (hr in 1..6) pm else am
                    val second = if (hr in 1..6) am else pm
                    val nowT = now.toLocalTime()
                    when {
                        baseDate.atTime(first, minute).toLocalTime().isAfter(nowT) -> first
                        second != 0 && baseDate.atTime(second, minute).toLocalTime().isAfter(nowT) -> second
                        else -> first
                    }
                }
            }
        } else {
            h24 = when (period) {
                P.DAWN -> 5; P.MORNING -> 8; P.NOON -> 13; P.AFTERNOON -> 16; P.EVENING -> 18; P.NIGHT -> 21; null -> 8
            }
            if (period == P.DAWN) minute = 30
        }

        var at = baseDate.plusDays(extraDay).atTime(h24, minute)
        if (!at.isAfter(now)) {
            at = when {
                weekday -> at.plusDays(7)
                !dayGiven -> at.plusDays(1)
                else -> at
            }
        }
        return at
    }

    fun toMillis(t: LocalDateTime): Long = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun fromMillis(ms: Long): LocalDateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), ZoneId.systemDefault())

    fun periodWord(h: Int) = when (h) {
        in 4..5 -> "ভোর"; in 6..11 -> "সকাল"; in 12..14 -> "দুপুর"; in 15..17 -> "বিকেল"; in 18..19 -> "সন্ধ্যা"; else -> "রাত"
    }

    fun clock(at: LocalDateTime): String {
        val h12 = if (at.hour % 12 == 0) 12 else at.hour % 12
        return if (at.minute == 0) "${Bn.bn(h12)}টা" else "${Bn.bn(h12)}:${Bn.bn("%02d".format(at.minute))}"
    }

    fun dayWord(at: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String =
        when (ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())) {
            0L -> "আজ"
            1L -> "আগামীকাল"
            2L -> "পরশু"
            else -> "${Bn.bn(at.dayOfMonth)} ${Bn.MONTHS[at.monthValue - 1]} (${Bn.WEEK[at.dayOfWeek]})"
        }

    /** "আগামীকাল সকাল ১০টা" */
    fun say(at: LocalDateTime, now: LocalDateTime = LocalDateTime.now()) = "${dayWord(at, now)} ${periodWord(at.hour)} ${clock(at)}"
    fun say(ms: Long) = say(fromMillis(ms))

    /** "আগামীকাল সকাল ১০টায়" */
    fun sayAt(at: LocalDateTime): String { val s = say(at); return if (s.endsWith("টা")) s + Bn.nukta("য়") else "$s-এ" }

    fun nowLine(now: LocalDateTime = LocalDateTime.now()): String =
        "${Bn.WEEK[now.dayOfWeek]}, ${Bn.bn(now.dayOfMonth)} ${Bn.MONTHS[now.monthValue - 1]} ${Bn.bn(now.year)}, ${periodWord(now.hour)} ${clock(now)}"
}
