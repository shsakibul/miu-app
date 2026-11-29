package com.shsakib.miu.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.shsakib.miu.MiuApp
import com.shsakib.miu.R
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.Prayer
import com.shsakib.miu.data.Reminder
import com.shsakib.miu.ui.MainActivity
import com.shsakib.miu.ui.MiuWidget
import java.time.LocalDate
import java.time.LocalDateTime

/** Reminders & alarms use the phone's own AlarmManager, so they ring even without internet or the gadget. */
object Alarms {
    const val CH_ALARM = "miu_alarm"
    const val CH_SOFT = "miu_soft"
    private const val ACTION_FIRE = "com.shsakib.miu.FIRE"
    const val ACTION_STOP = "com.shsakib.miu.STOP"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, "মিউ-এর অ্যালার্ম ও রিমাইন্ডার", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_SOFT, "মিউ-এর নামাজ, সকাল ও টাইমার", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), attrs)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
    }

    private fun firePi(ctx: Context, id: Long) = PendingIntent.getBroadcast(
        ctx, id.toInt(),
        Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun canExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    fun schedule(ctx: Context, r: Reminder) {
        if (r.done || r.at <= System.currentTimeMillis()) return
        val am = ctx.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(ctx, 7, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        try {
            if (canExact(ctx)) am.setAlarmClock(AlarmManager.AlarmClockInfo(r.at, show), firePi(ctx, r.id))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, firePi(ctx, r.id))
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, firePi(ctx, r.id))
        }
    }

    fun cancel(ctx: Context, id: Long) {
        ctx.getSystemService(AlarmManager::class.java).cancel(firePi(ctx, id))
        ctx.getSystemService(NotificationManager::class.java).cancel(id.toInt())
    }

    fun remove(ctx: Context, id: Long) { cancel(ctx, id); MiuApp.get(ctx).store.removeReminder(id) }

    fun rescheduleAll(ctx: Context) {
        val app = MiuApp.get(ctx)
        val now = System.currentTimeMillis()
        // Repeating reminders whose time passed while the phone was off move to their next time.
        app.store.value.reminders.filter { !it.done && it.at <= now && it.repeat != "none" }.forEach { app.store.replaceReminder(it.copy(at = nextAt(it.at, it.repeat))) }
        app.store.value.reminders.forEach { schedule(ctx, it) }
        ensurePrayer(ctx); ensureMorning(ctx); ensureWater(ctx); ensureCheckins(ctx)
    }

    fun nextAt(at: Long, repeat: String): Long {
        var t = BanglaTime.fromMillis(at)
        val now = LocalDateTime.now()
        while (!t.isAfter(now)) t = when (repeat) { "weekly" -> t.plusWeeks(1); "yearly" -> t.plusYears(1); else -> t.plusDays(1) }
        return BanglaTime.toMillis(t)
    }

    /** Keep exactly one upcoming prayer reminder when the option is on. */
    fun ensurePrayer(ctx: Context) {
        val app = MiuApp.get(ctx)
        val s = app.store.value.settings
        val old = app.store.value.reminders.filter { it.kind == "prayer" }
        val now = System.currentTimeMillis()
        if (!s.prayerEnabled) { old.forEach { remove(ctx, it.id) }; return }
        if (old.any { !it.done && it.at > now }) return
        old.forEach { remove(ctx, it.id) }
        val (name, at) = Prayer.next(s.lat, s.lon)
        schedule(ctx, app.store.addReminder(name, BanglaTime.toMillis(at), false, kind = "prayer"))
    }

    fun ensureMorning(ctx: Context) {
        val app = MiuApp.get(ctx)
        val s = app.store.value.settings
        app.store.value.reminders.filter { it.kind == "morning" }.forEach { remove(ctx, it.id) }
        if (!s.morningEnabled) return
        var at = LocalDate.now().atTime(s.morningHour, s.morningMinute)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        schedule(ctx, app.store.addReminder("সকালের শুভেচ্ছা", BanglaTime.toMillis(at), false, kind = "morning", repeat = "daily"))
    }

    /** Gentle water reminders through the day (9am–9pm, every 2 hours). */
    fun ensureWater(ctx: Context) {
        val app = MiuApp.get(ctx)
        val on = app.store.value.settings.waterEnabled
        val existing = app.store.value.reminders.filter { it.kind == "water" }
        if (on && existing.size == 7) return
        existing.forEach { remove(ctx, it.id) }
        if (!on) return
        for (h in listOf(9, 11, 13, 15, 17, 19, 21)) {
            var at = LocalDate.now().atTime(h, 0)
            if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
            schedule(ctx, app.store.addReminder("পানি খাওয়ার সময়", BanglaTime.toMillis(at), false, kind = "water", repeat = "daily"))
        }
    }

    /** Miu checks in on her own twice a day (lunch and night) — you can reply from the notification. */
    fun ensureCheckins(ctx: Context) {
        val app = MiuApp.get(ctx)
        val on = app.store.value.settings.checkinEnabled
        val existing = app.store.value.reminders.filter { it.kind == "checkin" }
        if (on && existing.size == 2) return
        existing.forEach { remove(ctx, it.id) }
        if (!on) return
        for ((h, m, tag) in listOf(Triple(13, 30, "noon"), Triple(21, 30, "night"))) {
            var at = LocalDate.now().atTime(h, m)
            if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
            schedule(ctx, app.store.addReminder(tag, BanglaTime.toMillis(at), false, kind = "checkin", repeat = "daily"))
        }
    }

    fun message(app: MiuApp, r: Reminder): String {
        val p = app.store.value.profile
        val call = p.callMe.ifBlank { p.name.ifBlank { "বন্ধু" } }
        return when (r.kind) {
            "prayer" -> "$call, ${r.title}-এর নামাজের সময় হয়েছে। চলো নামাজ পড়ে নিই।"
            "focus" -> if (r.title.contains("বিরতি")) "$call, বিরতি শেষ! চলো আবার পড়তে বসি।"
                       else "দারুণ $call! পড়ার সময় শেষ। এবার একটু বিরতি নাও, পানি খাও।"
            "morning" -> "শুভ সকাল $call!"
            "water" -> "$call, এক গ্লাস পানি খেয়ে নাও তো!"
            "birthday" -> "$call, ${r.title}! শুভেচ্ছা জানাতে ভুলো না।"
            "alarm" -> if (r.title.isBlank() || r.title == "অ্যালার্ম")
                "$call, ওঠো ওঠো! ${BanglaTime.clock(BanglaTime.fromMillis(r.at))} বেজে গেছে।" else "$call, ${r.title}! সময় হয়ে গেছে।"
            else -> "$call, মনে আছে? ${r.title}। সময় হয়ে গেছে!"
        }
    }

    fun ring(ctx: Context, r: Reminder) {
        val full = Intent(ctx, AlarmActivity::class.java).putExtra("id", r.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val fpi = PendingIntent.getActivity(ctx, r.id.toInt(), full, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getBroadcast(
            ctx, r.id.toInt() + 1,
            Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_STOP).putExtra("id", r.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val loud = r.kind == "alarm" || r.kind == "remind"
        val title = when (r.kind) {
            "alarm" -> "মিউ · অ্যালার্ম"; "prayer" -> "${r.title}-এর নামাজের সময়"; "focus" -> "টাইমার শেষ"
            "morning" -> "শুভ সকাল"; "water" -> "পানি খাওয়ার সময়"; "birthday" -> "জন্মদিন"; else -> "মিউ মনে করিয়ে দিচ্ছে"
        }
        val n = NotificationCompat.Builder(ctx, if (loud) CH_ALARM else CH_SOFT)
            .setSmallIcon(R.drawable.ic_stat_miu)
            .setContentTitle(title)
            .setContentText(if (r.kind == "remind" || r.kind == "alarm") r.title else Alarms.message(MiuApp.get(ctx), r))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fpi)
            .apply { if (r.kind != "water") setFullScreenIntent(fpi, true) }
            .addAction(0, "বন্ধ করো", stop)
            .setAutoCancel(true)
            .build()
        if (loud) n.flags = n.flags or Notification.FLAG_INSISTENT
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(r.id.toInt(), n) }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = MiuApp.get(ctx)
        val id = intent.getLongExtra("id", -1L)
        if (intent.action == Alarms.ACTION_STOP) {
            ctx.getSystemService(NotificationManager::class.java).cancel(id.toInt())
            AlarmActivity.current?.finish()
            return
        }
        val r = app.store.value.reminders.firstOrNull { it.id == id } ?: return
        if (r.done) return
        if (r.repeat != "none") {
            val next = r.copy(at = Alarms.nextAt(r.at, r.repeat))
            app.store.replaceReminder(next)
            Alarms.schedule(ctx, next)
        } else app.store.markFired(id)
        if (r.kind == "checkin") { CheckIn.post(ctx, r.title); MiuWidget.refresh(ctx); return }
        when (r.kind) {
            "prayer" -> Alarms.ensurePrayer(ctx)
            "focus" -> {
                val f = app.store.value.focus
                val today = LocalDate.now().toString()
                val count = if (r.title.contains("বিরতি")) f.doneCount else (if (f.doneDay == today) f.doneCount + 1 else 1)
                app.store.setFocus(f.copy(endAt = 0, pausedLeftMs = 0, reminderId = 0, doneDay = today, doneCount = count))
                if (!r.title.contains("বিরতি")) app.store.logFocus()
            }
        }
        Alarms.ring(ctx, r)
        MiuWidget.refresh(ctx)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Alarms.rescheduleAll(ctx)
        MiuWidget.refresh(ctx)
    }
}
