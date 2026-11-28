package com.shsakib.miu

import android.app.Application
import android.content.Context
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.brain.Brain
import com.shsakib.miu.brain.ModelManager
import com.shsakib.miu.data.Store
import com.shsakib.miu.voice.Ear
import com.shsakib.miu.voice.Voice

class MiuApp : Application() {
    lateinit var store: Store; private set
    val voice by lazy { Voice(this) }
    val ear by lazy { Ear(this) }
    val brain by lazy { Brain(this) }
    val models by lazy { ModelManager(this, store) }
    val miu by lazy { MiuController(this) }

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        Alarms.createChannels(this)
        Alarms.rescheduleAll(this)
    }

    companion object {
        fun get(ctx: Context) = ctx.applicationContext as MiuApp
    }
}
