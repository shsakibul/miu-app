package com.shsakib.miu.alarm

import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.shsakib.miu.MiuApp
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.ui.CatFace
import com.shsakib.miu.ui.Mood
import com.shsakib.miu.ui.MiuTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AlarmActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private var loop: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = this
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val app = MiuApp.get(this)
        val id = intent.getLongExtra("id", -1L)
        getSystemService(NotificationManager::class.java).cancel(id.toInt())
        val r = app.store.value.reminders.firstOrNull { it.id == id }
        val title = r?.title ?: "সময় হয়েছে"
        val time = r?.let { BanglaTime.clock(BanglaTime.fromMillis(it.at)) } ?: ""
        val msg = r?.let { Alarms.message(app, it) } ?: "সময় হয়ে গেছে!"

        setContent {
            MiuTheme {
                Column(
                    Modifier.fillMaxSize().background(Color(0xFF14162A)).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CatFace(Mood.TALKING, 0f, Modifier.fillMaxWidth().aspectRatio(1.6f))
                    Spacer(Modifier.height(24.dp))
                    Text(time, color = Color(0xFF6FF3FF), fontSize = 56.sp, fontWeight = FontWeight.Bold)
                    Text(title, color = Color.White, fontSize = 26.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(40.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        OutlinedButton(onClick = {
                            if (r != null) {
                                val s = app.store.addReminder(r.title, System.currentTimeMillis() + 10 * 60_000L, r.alarm)
                                Alarms.schedule(this@AlarmActivity, s)
                            }
                            stopAll(); finish()
                        }, shape = RoundedCornerShape(50)) { Text("১০ মিনিট পরে", color = Color.White, fontSize = 18.sp) }
                        Button(
                            onClick = { stopAll(); finish() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF8A73)),
                            shape = RoundedCornerShape(50),
                        ) { Text("বন্ধ করো", fontSize = 18.sp) }
                    }
                }
            }
        }

        loop = lifecycleScope.launch {
            val s = app.store.value.settings
            repeat(8) {
                startRing(); delay(5000); stopRing()
                app.voice.speak(msg, s.pitch, s.rate, alarm = true)
                delay(7000)
            }
            finish()
        }
    }

    private fun startRing() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                setDataSource(this@AlarmActivity, uri)
                isLooping = true
                prepare(); start()
            }
        }
    }

    private fun stopRing() { runCatching { player?.stop(); player?.release() }; player = null }

    private fun stopAll() {
        loop?.cancel(); stopRing(); MiuApp.get(this).voice.stop()
    }

    override fun onDestroy() {
        stopAll()
        if (current === this) current = null
        super.onDestroy()
    }

    companion object { @Volatile var current: AlarmActivity? = null }
}
