package com.shsakib.miu.alarm

import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.shsakib.miu.MiuApp
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.brain.Feel
import com.shsakib.miu.brain.Weather
import com.shsakib.miu.data.HabitStats
import com.shsakib.miu.data.look
import com.shsakib.miu.ui.Act
import com.shsakib.miu.ui.C
import com.shsakib.miu.ui.CatView
import com.shsakib.miu.ui.GhostButton
import com.shsakib.miu.ui.GradButton
import com.shsakib.miu.ui.MiuTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalDateTime

class AlarmActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private var loop: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = this
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true); setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val app = MiuApp.get(this)
        val id = intent.getLongExtra("id", -1L)
        getSystemService(NotificationManager::class.java).cancel(id.toInt())
        val r = app.store.value.reminders.firstOrNull { it.id == id }
        val kind = r?.kind ?: "remind"
        val title = when (kind) {
            "prayer" -> "${r?.title}-এর নামাজ"
            "morning" -> "শুভ সকাল!"
            "focus" -> r?.title ?: "টাইমার শেষ"
            else -> r?.title ?: "সময় হয়েছে"
        }
        val time = BanglaTime.clock(LocalDateTime.now())
        val loud = kind == "alarm" || kind == "remind"

        setContent {
            MiuTheme {
                val speaking by app.voice.speaking.collectAsState()
                Column(
                    Modifier.fillMaxSize().background(C.bgBrush).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CatView(if (kind == "morning" || kind == "focus") Feel.HAPPY else Feel.SURPRISED, if (speaking) Act.TALKING else Act.IDLE, 0f,
                        Modifier.fillMaxWidth().height(260.dp), look = app.store.value.settings.look())
                    Spacer(Modifier.height(16.dp))
                    Text(time, color = C.cyan, fontSize = 60.sp, fontWeight = FontWeight.Bold)
                    Text(title, color = C.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(40.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (loud && r != null) GhostButton("১০ মিনিট পরে") {
                            val s = app.store.addReminder(r.title, System.currentTimeMillis() + 10 * 60_000L, r.alarm)
                            Alarms.schedule(this@AlarmActivity, s)
                            stopAll(); finish()
                        }
                        if (kind == "focus" && r?.title?.contains("বিরতি") == false) GhostButton("৫ মিনিট বিরতি") {
                            Focuser.start(this@AlarmActivity, 5, "break"); stopAll(); finish()
                        }
                        GradButton("ঠিক আছে", coral = true) { stopAll(); finish() }
                    }
                }
            }
        }

        loop = lifecycleScope.launch {
            val s = app.store.value.settings
            val msg = if (kind == "morning") morningBrief(app) else r?.let { Alarms.message(app, it) } ?: "সময় হয়ে গেছে!"
            val rounds = if (loud) 8 else 1
            repeat(rounds) {
                startRing(); delay(if (loud) 5000 else 1800); stopRing()
                app.voice.speak(msg, s.pitch, s.rate, alarm = true)
                delay(800)
                withTimeoutOrNull(30_000) { app.voice.speaking.first { !it } }
                if (loud) delay(5000)
            }
            if (loud) finish()
        }
    }

    private suspend fun morningBrief(app: MiuApp): String {
        val db = app.store.value
        val s = db.settings
        val call = db.profile.callMe.ifBlank { db.profile.name.ifBlank { "বন্ধু" } }
        val sb = StringBuilder("শুভ সকাল $call! আজ ${BanglaTime.nowLine().substringBeforeLast(",")}। ")
        withTimeoutOrNull(5000) { Weather.get(s.lat, s.lon) }?.let { sb.append(it.sentence(s.city)).append(" ") ; if (it.rain >= 50) sb.append("ছাতা নিতে ভুলো না! ") }
        val end = LocalDate.now().plusDays(1).atStartOfDay()
        val today = db.reminders.filter { !it.done && it.kind in listOf("remind", "alarm") && it.at < BanglaTime.toMillis(end) && it.at > System.currentTimeMillis() }.sortedBy { it.at }
        if (today.isNotEmpty()) sb.append("আজকের রিমাইন্ডার: ").append(today.take(4).joinToString(", ") { "${BanglaTime.clock(BanglaTime.fromMillis(it.at))}-এ ${it.title}" }).append("। ")
        val tasks = db.tasks.filter { !it.done }
        if (tasks.isNotEmpty()) sb.append("কাজের তালিকায় ${Bn.bn(tasks.size)}টা কাজ বাকি। ")
        val cd = db.countdowns.filter { it.day >= LocalDate.now().toEpochDay() }.minByOrNull { it.day }
        if (cd != null) sb.append("${cd.title}-এর আর ${Bn.bn((cd.day - LocalDate.now().toEpochDay()).toInt())} দিন বাকি। ")
        if (db.habits.isNotEmpty()) sb.append("আজকের অভ্যাসগুলো পূরণ করতে ভুলো না, ${db.habits.maxOfOrNull { HabitStats.streak(it) }?.takeIf { it > 1 }?.let { "তোমার ${Bn.bn(it)} দিনের ধারা চলছে!" } ?: "চলো শুরু করি!"}")
        return sb.toString()
    }

    private fun startRing() {
        runCatching {
            val loud = intent.getLongExtra("id", -1L).let { id -> MiuApp.get(this).store.value.reminders.firstOrNull { it.id == id }?.kind } in listOf(null, "alarm", "remind")
            val uri = RingtoneManager.getDefaultUri(if (loud) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@AlarmActivity, uri)
                isLooping = loud
                prepare(); start()
            }
        }
    }

    private fun stopRing() { runCatching { player?.stop(); player?.release() }; player = null }

    private fun stopAll() { loop?.cancel(); stopRing(); MiuApp.get(this).voice.stop() }

    override fun onDestroy() {
        stopAll()
        if (current === this) current = null
        super.onDestroy()
    }

    companion object { @Volatile var current: AlarmActivity? = null }
}
