package com.shsakib.miu.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.MiuApp
import com.shsakib.miu.R
import com.shsakib.miu.alarm.Focuser
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.brain.Prayer
import com.shsakib.miu.brain.Weather
import com.shsakib.miu.data.HabitStats
import com.shsakib.miu.data.look
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun HomeScreen(app: MiuApp, ui: UiActions) {
    val db by app.store.db.collectAsState()
    val feel by app.miu.feel.collectAsState()
    val act by app.miu.act.collectAsState()
    val level by app.ear.level.collectAsState()
    val live by app.miu.live.collectAsState()
    val heard by app.ear.partial.collectAsState()
    var weather by remember { mutableStateOf<Weather.Now?>(null) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(db.settings.lat, db.settings.lon) { weather = Weather.get(db.settings.lat, db.settings.lon) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = LocalDateTime.now() } }

    val call = db.profile.callMe.ifBlank { db.profile.name.ifBlank { "বন্ধু" } }
    val greet = when (now.hour) { in 4..11 -> "শুভ সকাল"; in 12..15 -> "শুভ দুপুর"; in 16..18 -> "শুভ বিকেল"; else -> "শুভ সন্ধ্যা" }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 120.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("${Bn.WEEK[now.dayOfWeek]} · ${Bn.bn(now.dayOfMonth)} ${Bn.MONTHS[now.monthValue - 1]}".uppercase())
                Text("$greet, $call", color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(C.card2).border(1.dp, C.line, CircleShape).clickable { ui.openMe() },
                contentAlignment = Alignment.Center,
            ) { Icon(androidx.compose.material.icons.Icons.Rounded.Settings, "সেটিংস", tint = C.text, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(C.card2).border(1.5.dp, C.cyan.copy(alpha = 0.5f), CircleShape).clickable { ui.openMe() },
                contentAlignment = Alignment.Center,
            ) { Image(painterResource(R.drawable.miu_logo), "আমি", Modifier.size(34.dp)) }
        }

        // Hero: Miu
        Glass(Modifier.fillMaxWidth().padding(top = 16.dp), radius = 30.dp, padding = 0.dp,
            brush = Brush.verticalGradient(listOf(Color(0xFF16224A), Color(0xFF0E1533)))) {
            Box(Modifier.fillMaxWidth().height(250.dp).pointerInput(Unit) {
                detectTapGestures(onTap = { ui.askMic() }, onLongPress = { app.miu.pet() })
            }) {
                CatView(feel, act, level, Modifier.fillMaxSize().padding(top = 8.dp), look = db.settings.look())
                Box(Modifier.align(Alignment.TopStart).padding(14.dp).clip(RoundedCornerShape(50)).background(Color(0x33000000)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    val dotColor = if (app.miu.hasKey() || act != Act.IDLE) C.cyan else C.coral
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (act) { Act.LISTENING -> "শুনছি"; Act.THINKING -> "ভাবছি"; Act.TALKING -> "বলছি"; else -> if (app.miu.hasKey()) "অনলাইন" else "API কী নেই" },
                            color = dotColor, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
                // feed & pet
                Column(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
                    val hungry = System.currentTimeMillis() - db.petFedAt > 8 * 3_600_000L
                    Box(Modifier.size(40.dp).clip(CircleShape).background(if (hungry) C.coralGrad else Brush.linearGradient(listOf(Color(0x33000000), Color(0x33000000)))).clickable { app.miu.feed() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Restaurant, "খাওয়াও", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x33000000)).clickable { app.miu.pet() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Favorite, "আদর করো", tint = C.pink, modifier = Modifier.size(20.dp))
                    }
                }
                if (System.currentTimeMillis() - db.petFedAt > 8 * 3_600_000L)
                    Text("মিউ-এর খিদে পেয়েছে", color = C.coral, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 10.dp))
            }
            val bubble = when {
                act == Act.LISTENING -> if (heard.isBlank()) "বলো, আমি শুনছি…" else "“$heard”"
                !live.isNullOrBlank() -> live!!
                else -> db.chats.lastOrNull { it.role == "miu" }?.text ?: "আমাকে ডাকো! মাইকে চাপো, অথবা বলো “শোনো মিউ”।"
            }
            Text(bubble, color = C.text, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 16.dp).clickable { ui.goTab(1) })
        }

        if (!app.miu.hasKey()) {
            Glass(Modifier.fillMaxWidth().padding(top = 12.dp), brush = Brush.linearGradient(listOf(Color(0x33FF8A73), Color(0x22FF5E8A))), onClick = { ui.openMe() }) {
                Text("মিউ-এর মাথা চালু করো", color = C.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("‘আমি’ পেজে Gemini বা Groq-এর ফ্রি API কী বসাও — তারপর মিউ গল্প করবে।", color = C.soft, fontSize = 13.sp)
            }
        }

        // Next reminder + weather
        val nowMs = System.currentTimeMillis()
        val next = db.reminders.filter { !it.done && it.at > nowMs && it.kind in listOf("remind", "alarm") }.minByOrNull { it.at }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glass(Modifier.weight(1f).height(128.dp), onClick = { ui.goTab(2) }) {
                Label("পরের রিমাইন্ডার")
                Spacer(Modifier.height(8.dp))
                if (next == null) Text("কিছু নেই", color = C.soft, fontSize = 15.sp)
                else {
                    Text(next.title, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(BanglaTime.say(next.at), color = C.cyan, fontSize = 12.sp)
                }
            }
            Glass(Modifier.weight(1f).height(128.dp)) {
                Label(db.settings.city.uppercase())
                Spacer(Modifier.height(6.dp))
                val w = weather
                if (w == null) Text("আবহাওয়া লোড হচ্ছে…", color = C.soft, fontSize = 13.sp)
                else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${Bn.bn(w.temp)}°", color = C.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Icon(MiuIcons.weather(w.code), null, tint = if (w.code == 0) Color(0xFFFFD36B) else C.cyan, modifier = Modifier.size(28.dp))
                    }
                    Text(w.text + if (w.rain >= 30) " · বৃষ্টি ${Bn.bn(w.rain)}%" else "", color = C.soft, fontSize = 12.sp, maxLines = 1)
                }
            }
        }

        // Habits progress + focus
        val doneH = db.habits.count { HabitStats.doneToday(it) }
        val best = db.habits.maxOfOrNull { HabitStats.streak(it) } ?: 0
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glass(Modifier.weight(1f).height(150.dp), onClick = { ui.goTab(3) }) {
                Label("আজকের অভ্যাস", C.lime)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                        Ring(if (db.habits.isEmpty()) 0f else doneH.toFloat() / db.habits.size, Modifier.fillMaxSize(), 7.dp,
                            Brush.linearGradient(listOf(C.lime, Color(0xFF4DE8A0))))
                        Text("${Bn.bn(doneH)}/${Bn.bn(db.habits.size)}", color = C.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.LocalFireDepartment, null, tint = C.coral, modifier = Modifier.size(20.dp)); Text(Bn.bn(best), color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                        Text("দিনের ধারা", color = C.soft, fontSize = 12.sp)
                    }
                }
            }
            val f = db.focus
            Glass(Modifier.weight(1f).height(150.dp), onClick = { ui.goTab(3) }) {
                Label("পড়ার টাইমার", C.coral)
                Spacer(Modifier.height(8.dp))
                var left by remember { mutableStateOf(0L) }
                LaunchedEffect(f.endAt, f.pausedLeftMs) { while (true) { left = if (f.endAt > 0) (f.endAt - System.currentTimeMillis()).coerceAtLeast(0) else f.pausedLeftMs; delay(1000) } }
                if (f.endAt > 0 || f.pausedLeftMs > 0) {
                    Text(mmss(left), color = C.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(if (f.endAt > 0) (if (f.mode == "break") "বিরতি চলছে" else "পড়া চলছে") else "থেমে আছে", color = C.soft, fontSize = 12.sp)
                } else {
                    Text("২৫:০০", color = C.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("আজ ${Bn.bn(if (f.doneDay == LocalDate.now().toString()) f.doneCount else 0)} সেশন", color = C.soft, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { Focuser.start(app, 25) }) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.PlayArrow, null, tint = C.coral, modifier = Modifier.size(18.dp))
                        Text("শুরু করো", color = C.coral, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Prayer
        val (pName, pAt) = Prayer.next(db.settings.lat, db.settings.lon, now)
        val mins = java.time.Duration.between(now, pAt).toMinutes()
        Glass(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(MiuIcons.mosque, C.cyan, 46.dp, 24.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Label("পরের নামাজ")
                    Text("$pName · ${BanglaTime.clock(pAt)}", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(if (mins >= 60) "${Bn.bn((mins / 60).toInt())} ঘ ${Bn.bn((mins % 60).toInt())} মি" else "${Bn.bn(mins.toInt())} মিনিট", color = C.cyan, fontSize = 13.sp)
            }
        }

        // Countdowns
        val today = LocalDate.now().toEpochDay()
        val cds = db.countdowns.filter { it.day >= today }.sortedBy { it.day }
        if (cds.isNotEmpty()) {
            SectionTitle("কাউন্টডাউন")
            cds.take(3).forEach { cd ->
                Glass(Modifier.fillMaxWidth().padding(bottom = 10.dp), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.HourglassTop, C.coral, 38.dp, 20.dp); Spacer(Modifier.width(10.dp))
                        Text(cd.title, color = C.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        val d = (cd.day - today).toInt()
                        Text(if (d == 0) "আজই!" else "আর ${Bn.bn(d)} দিন", color = C.coral, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

fun mmss(ms: Long): String {
    val s = (ms / 1000).toInt()
    return Bn.bn("%02d:%02d".format(s / 60, s % 60))
}
