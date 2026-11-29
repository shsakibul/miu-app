package com.shsakib.miu.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.shsakib.miu.MiuApp
import com.shsakib.miu.R
import com.shsakib.miu.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Miu starts a little conversation by herself; you can answer right from the notification. */
object CheckIn {
    private const val CH = "miu_chat"
    const val NID = 5151
    const val KEY = "reply"

    private fun channel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CH, "মিউ-এর বার্তা", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun post(ctx: Context, tag: String) {
        val app = MiuApp.get(ctx)
        val db = app.store.value
        val call = db.profile.callMe.ifBlank { db.profile.name.ifBlank { "দোস্ত" } }
        val hungry = System.currentTimeMillis() - db.petFedAt > 8 * 3_600_000L
        val lines = if (tag == "night") listOf(
            "$call, আজ দিনটা কেমন গেল? ১ থেকে ৫-এর মধ্যে বলো তো।",
            "ঘুমানোর আগে একটু গল্প করবে, $call? আজ কী কী হলো?",
            "$call, আজকের কাজগুলো শেষ হয়েছে? বেশি রাত জেগো না কিন্তু।",
        ) else listOf(
            "$call, দুপুরে খেয়েছ তো?",
            "কাজ কেমন চলছে, $call? একটু পানি খেয়ে নাও।",
            "এই $call, কী করছ এখন? একটু মনে পড়ল তোমাকে।",
        )
        var text = lines.random()
        if (hungry) text += " আর হ্যাঁ, আমারও একটু খিদে পেয়েছে!"
        app.store.addChat("miu", text)
        show(ctx, text)
    }

    fun show(ctx: Context, text: String) {
        channel(ctx)
        val open = PendingIntent.getActivity(ctx, 31, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val replyPi = PendingIntent.getBroadcast(
            ctx, 32, Intent(ctx, ReplyReceiver::class.java),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val input = RemoteInput.Builder(KEY).setLabel("মিউকে লেখো…").build()
        val action = NotificationCompat.Action.Builder(R.drawable.ic_stat_miu, "উত্তর দাও", replyPi).addRemoteInput(input).build()
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat_miu)
            .setContentTitle("মিউ")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(action)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NID, n) }
    }
}

class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(CheckIn.KEY)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        val app = MiuApp.get(ctx)
        val pending = goAsync()
        CheckIn.show(ctx, "ভাবছি…")
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            try {
                app.miu.send(text, quiet = true)
                delay(300)
                withTimeoutOrNull(50_000) { app.miu.busy.first { !it } }
                CheckIn.show(ctx, app.miu.lastReply.value.ifBlank { "এখন উত্তর দিতে পারছি না, অ্যাপটা একবার খোলো তো।" })
            } finally {
                pending.finish()
            }
        }
    }
}
