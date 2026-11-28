package com.shsakib.miu.alarm

import android.content.Context
import com.shsakib.miu.MiuApp

/** Study timer (পড়ার টাইমার) built on the alarm system, so it rings even if the app is closed. */
object Focuser {
    fun start(ctx: Context, minutes: Int, mode: String = "study") {
        val app = MiuApp.get(ctx)
        clearReminder(ctx)
        val end = System.currentTimeMillis() + minutes * 60_000L
        val r = app.store.addReminder(if (mode == "break") "বিরতি শেষ" else "পড়ার সময় শেষ", end, false, kind = "focus")
        Alarms.schedule(ctx, r)
        app.store.setFocus(app.store.value.focus.copy(endAt = end, mode = mode, minutes = minutes, pausedLeftMs = 0, reminderId = r.id))
    }

    fun pause(ctx: Context) {
        val app = MiuApp.get(ctx)
        val f = app.store.value.focus
        if (f.endAt == 0L) return
        val left = (f.endAt - System.currentTimeMillis()).coerceAtLeast(1000)
        clearReminder(ctx)
        app.store.setFocus(f.copy(endAt = 0, pausedLeftMs = left, reminderId = 0))
    }

    fun resume(ctx: Context) {
        val app = MiuApp.get(ctx)
        val f = app.store.value.focus
        if (f.pausedLeftMs <= 0) return
        val end = System.currentTimeMillis() + f.pausedLeftMs
        val r = app.store.addReminder(if (f.mode == "break") "বিরতি শেষ" else "পড়ার সময় শেষ", end, false, kind = "focus")
        Alarms.schedule(ctx, r)
        app.store.setFocus(f.copy(endAt = end, pausedLeftMs = 0, reminderId = r.id))
    }

    fun stop(ctx: Context) {
        val app = MiuApp.get(ctx)
        clearReminder(ctx)
        app.store.setFocus(app.store.value.focus.copy(endAt = 0, pausedLeftMs = 0, reminderId = 0))
    }

    private fun clearReminder(ctx: Context) {
        val app = MiuApp.get(ctx)
        app.store.value.reminders.filter { it.kind == "focus" }.forEach { Alarms.remove(ctx, it.id) }
    }
}
