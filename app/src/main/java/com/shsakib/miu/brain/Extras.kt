package com.shsakib.miu.brain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** Free weather from Open-Meteo (no key needed). */
object Weather {
    data class Now(val temp: Int, val code: Int, val max: Int, val min: Int, val rain: Int, val humidity: Int) {
        val text get() = describe(code)
        val emoji get() = icon(code)
        fun sentence(city: String) =
            "$city-এ এখন ${Bn.bn(temp)}° সেলসিয়াস, $text। আজ সর্বোচ্চ ${Bn.bn(max)}°, সর্বনিম্ন ${Bn.bn(min)}°" +
                (if (rain >= 30) ", বৃষ্টির সম্ভাবনা ${Bn.bn(rain)}%" else "") + "।"
    }

    @Volatile private var cache: Pair<Long, Now>? = null

    suspend fun get(lat: Double, lon: Double): Now? = withContext(Dispatchers.IO) {
        cache?.let { if (System.currentTimeMillis() - it.first < 20 * 60_000L) return@withContext it.second }
        runCatching {
            val u = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code,relative_humidity_2m" +
                "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1"
            val c = URL(u).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            val js = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val cur = js.getJSONObject("current")
            val d = js.getJSONObject("daily")
            Now(
                cur.getDouble("temperature_2m").toInt(), cur.getInt("weather_code"),
                d.getJSONArray("temperature_2m_max").getDouble(0).toInt(),
                d.getJSONArray("temperature_2m_min").getDouble(0).toInt(),
                d.getJSONArray("precipitation_probability_max").optInt(0, 0),
                cur.optInt("relative_humidity_2m", 0),
            ).also { cache = System.currentTimeMillis() to it }
        }.getOrNull()
    }

    fun describe(c: Int) = when (c) {
        0 -> "আকাশ পরিষ্কার"
        1, 2 -> "আংশিক মেঘলা"
        3 -> "মেঘলা আকাশ"
        45, 48 -> "কুয়াশা"
        51, 53, 55, 56, 57 -> "গুঁড়ি গুঁড়ি বৃষ্টি"
        61, 63, 66, 80, 81 -> "বৃষ্টি"
        65, 67, 82 -> "ভারী বৃষ্টি"
        71, 73, 75, 77, 85, 86 -> "তুষারপাত"
        95, 96, 99 -> "বজ্রসহ বৃষ্টি"
        else -> "মোটামুটি আবহাওয়া"
    }

    fun icon(c: Int) = when (c) {
        0 -> "sun"; 1, 2 -> "partly"; 3, 45, 48 -> "cloud"
        in 51..67, in 80..82 -> "rain"; in 95..99 -> "storm"; else -> "partly"
    }
}

/** Prayer times calculated on the phone (Karachi method, Hanafi Asr — common in Bangladesh). */
object Prayer {
    val NAMES = listOf("ফজর", "সূর্যোদয়", "যোহর", "আসর", "মাগরিব", "এশা").map { Bn.nukta(it) }

    private fun rad(d: Double) = d * Math.PI / 180
    private fun deg(r: Double) = r * 180 / Math.PI
    private fun dsin(d: Double) = sin(rad(d)); private fun dcos(d: Double) = cos(rad(d)); private fun dtan(d: Double) = tan(rad(d))
    private fun darcsin(x: Double) = deg(asin(x)); private fun darccos(x: Double) = deg(acos(x.coerceIn(-1.0, 1.0)))
    private fun darctan2(y: Double, x: Double) = deg(atan2(y, x)); private fun darccot(x: Double) = deg(atan(1 / x))
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }

    private fun julian(d: LocalDate): Double {
        var y = d.year; var m = d.monthValue; val day = d.dayOfMonth
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0); val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sun(jd: Double): Pair<Double, Double> {
        val dd = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * dd, 360.0)
        val q = fix(280.459 + 0.98564736 * dd, 360.0)
        val l = fix(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g), 360.0)
        val e = 23.439 - 0.00000036 * dd
        val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15
        val eqt = q / 15 - fix(ra, 24.0)
        val decl = darcsin(dsin(e) * dsin(l))
        return decl to eqt
    }

    /** Returns the 6 times (fajr, sunrise, dhuhr, asr, maghrib, isha) for that date. */
    fun times(date: LocalDate, lat: Double, lon: Double, zone: ZoneId = ZoneId.systemDefault()): List<LocalTime> {
        val tz = zone.rules.getOffset(date.atStartOfDay()).totalSeconds / 3600.0
        val jd = julian(date) - lon / (15 * 24)
        fun midDay(t: Double) = fix(12 - sun(jd + t).second, 24.0)
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sun(jd + t).first
            val noon = midDay(t)
            val x = darccos((-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))) / 15
            return noon + if (ccw) -x else x
        }
        fun asr(factor: Double, t: Double): Double {
            val decl = sun(jd + t).first
            val angle = -darccot(factor + dtan(abs(lat - decl)))
            return angleTime(angle, t, false)
        }
        val raw = listOf(
            angleTime(18.0, 5 / 24.0, true),
            angleTime(0.833, 6 / 24.0, true),
            midDay(12 / 24.0),
            asr(2.0, 13 / 24.0),
            angleTime(0.833, 18 / 24.0, false),
            angleTime(18.0, 18 / 24.0, false),
        )
        val adjust = listOf(0.0, 0.0, 1.0, 0.0, 3.0, 0.0) // minutes, common local practice
        return raw.mapIndexed { i, h ->
            val v = fix(h + tz - lon / 15 + adjust[i] / 60.0, 24.0)
            val mins = (v * 60).toInt()
            LocalTime.of((mins / 60) % 24, mins % 60)
        }
    }

    /** Next prayer (skips sunrise). */
    fun next(lat: Double, lon: Double, now: LocalDateTime = LocalDateTime.now()): Pair<String, LocalDateTime> {
        for (dayOff in 0..1) {
            val d = now.toLocalDate().plusDays(dayOff.toLong())
            val t = times(d, lat, lon)
            for (i in t.indices) {
                if (i == 1) continue
                val at = d.atTime(t[i])
                if (at.isAfter(now)) return NAMES[i] to at
            }
        }
        return NAMES[0] to now.plusDays(1)
    }

    fun todayLine(lat: Double, lon: Double): String {
        val t = times(LocalDate.now(), lat, lon)
        return t.indices.joinToString(", ") { "${NAMES[it]} ${BanglaTime.clock(LocalDate.now().atTime(t[it]))}" }
    }
}

object Cities {
    val list = listOf(
        Triple("ঢাকা", 23.8103, 90.4125), Triple("চট্টগ্রাম", 22.3569, 91.7832), Triple("কুমিল্লা", 23.4607, 91.1809),
        Triple("সিলেট", 24.8949, 91.8687), Triple("রাজশাহী", 24.3745, 88.6042), Triple("খুলনা", 22.8456, 89.5403),
        Triple("বরিশাল", 22.7010, 90.3535), Triple("রংপুর", 25.7439, 89.2752), Triple("ময়মনসিংহ", 24.7471, 90.4203),
        Triple("গাজীপুর", 23.9999, 90.4203), Triple("নারায়ণগঞ্জ", 23.6238, 90.5000), Triple("কক্সবাজার", 21.4272, 92.0058),
    ).map { Triple(Bn.nukta(it.first), it.second, it.third) }
}
