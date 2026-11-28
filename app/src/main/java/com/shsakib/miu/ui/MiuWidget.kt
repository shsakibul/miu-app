package com.shsakib.miu.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import com.shsakib.miu.MiuApp
import com.shsakib.miu.R
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.data.HabitStats

/** Home-screen widget: Miu's face, the next reminder, and a mic button. */
class MiuWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = refresh(ctx)

    companion object {
        private val handler = Handler(Looper.getMainLooper())
        private var pending: Runnable? = null

        fun refreshSoon(ctx: Context) {
            pending?.let { handler.removeCallbacks(it) }
            val r = Runnable { refresh(ctx) }
            pending = r
            handler.postDelayed(r, 800)
        }

        fun refresh(ctx: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, MiuWidget::class.java))
                if (ids.isEmpty()) return
                val db = MiuApp.get(ctx).store.value
                val now = System.currentTimeMillis()
                val next = db.reminders.filter { !it.done && it.at > now && it.kind != "morning" }.minByOrNull { it.at }
                val doneH = db.habits.count { HabitStats.doneToday(it) }
                val line = when {
                    next != null -> (if (next.kind == "prayer") "🕌 " else if (next.alarm) "⏰ " else "🔔 ") + "${next.title} — ${BanglaTime.say(next.at)}"
                    db.habits.isNotEmpty() -> "🔥 আজকের অভ্যাস ${Bn.bn(doneH)}/${Bn.bn(db.habits.size)}"
                    else -> "মাইকে চাপো, কথা বলো"
                }
                val open = PendingIntent.getActivity(ctx, 21, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                val listen = PendingIntent.getActivity(
                    ctx, 22, Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACTION_LISTEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val call = db.profile.callMe.ifBlank { db.profile.name }
                val v = RemoteViews(ctx.packageName, R.layout.widget_miu).apply {
                    setTextViewText(R.id.w_title, if (call.isBlank()) "মিউ" else "মিউ · $call")
                    setTextViewText(R.id.w_line, line)
                    setOnClickPendingIntent(R.id.w_root, open)
                    setOnClickPendingIntent(R.id.w_mic, listen)
                }
                mgr.updateAppWidget(ids, v)
            }
        }
    }
}
