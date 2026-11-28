package com.shsakib.miu

import android.app.Application
import android.content.Context
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.data.Store
import com.shsakib.miu.ui.MiuWidget
import com.shsakib.miu.voice.Ear
import com.shsakib.miu.voice.Voice

class MiuApp : Application() {
    lateinit var store: Store; private set
    val voice by lazy { Voice(this).also { v -> v.preferred = { store.value.settings.voiceName } } }
    val ear by lazy { Ear(this) }
    val miu by lazy { MiuController(this) }

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        Alarms.createChannels(this)
        runCatching { Alarms.rescheduleAll(this) }
        store.onChange = { MiuWidget.refreshSoon(this) }
        // The old on-device model (v0.1) is no longer used: free that space.
        Thread {
            runCatching { java.io.File(getExternalFilesDir(null), "models").takeIf { it.exists() }?.deleteRecursively() }
            runCatching { getSharedPreferences("models", MODE_PRIVATE).edit().clear().apply() }
        }.start()
    }

    companion object {
        fun get(ctx: Context) = ctx.applicationContext as MiuApp
    }
}
