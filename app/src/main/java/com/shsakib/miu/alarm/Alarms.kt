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
import com.shsakib.miu.data.Reminder
import com.shsakib.miu.ui.MainActivity

/** Reminders & alarms use the phone's own AlarmManager, so they ring even without the AI or the gadget. */
object Alarms {
    const val CH_ALARM = "miu_alarm"
    private const val ACTION_FIRE = "com.shsakib.miu.FIRE"
    const val ACTION_STOP = "com.shsakib.miu.STOP"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CH_ALARM, "মিউ-এর অ্যালার্ম ও রিমাইন্ডার", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "রিমাইন্ডার ও অ্যালার্ম বাজবে"
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        nm.createNotificationChannel(ch)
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

    fun rescheduleAll(ctx: Context) {
        MiuApp.get(ctx).store.value.reminders.forEach { schedule(ctx, it) }
    }

    fun message(app: MiuApp, r: Reminder): String {
        val p = app.store.value.profile
        val call = p.callMe.ifBlank { p.name.ifBlank { "বন্ধু" } }
        return if (r.alarm && (r.title.isBlank() || r.title == "অ্যালার্ম"))
            "$call, ওঠো ওঠো! ${BanglaTime.clock(BanglaTime.fromMillis(r.at))} বেজে গেছে।"
        else "$call, মনে আছে? ${r.title}। সময় হয়ে গেছে!"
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
        val n = NotificationCompat.Builder(ctx, CH_ALARM)
            .setSmallIcon(R.drawable.ic_stat_miu)
            .setContentTitle(if (r.alarm) "মিউ ⏰ অ্যালার্ম" else "মিউ মনে করিয়ে দিচ্ছে")
            .setContentText(r.title)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fpi, true)
            .setContentIntent(fpi)
            .addAction(0, "বন্ধ করো", stop)
            .setAutoCancel(true)
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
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
        app.store.markFired(id)
        Alarms.ring(ctx, r)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { Alarms.rescheduleAll(ctx) }
}
