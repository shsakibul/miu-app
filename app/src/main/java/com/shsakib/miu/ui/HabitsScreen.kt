package com.shsakib.miu.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.material.icons.rounded.SentimentNeutral
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.SentimentVeryDissatisfied
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.MiuApp
import com.shsakib.miu.alarm.Focuser
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.data.HabitStats
import com.shsakib.miu.data.look
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun HabitsScreen(app: MiuApp) {
    val db by app.store.db.collectAsState()
    val f = db.focus
    var left by remember { mutableStateOf(0L) }
    var preset by remember { mutableIntStateOf(25) }
    LaunchedEffect(f.endAt, f.pausedLeftMs) {
        while (true) { left = if (f.endAt > 0) (f.endAt - System.currentTimeMillis()).coerceAtLeast(0) else f.pausedLeftMs; delay(500) }
    }
    val running = f.endAt > 0
    val paused = !running && f.pausedLeftMs > 0
    val total = (if (running || paused) f.minutes else preset) * 60_000L

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 120.dp)) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Label("প্রতিদিন একটু একটু", C.lime)
            Text("পড়া ও অভ্যাস", color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }

        // Focus timer
        Glass(Modifier.fillMaxWidth(), radius = 28.dp, brush = Brush.verticalGradient(listOf(Color(0xFF1B2450), Color(0xFF10163A)))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(if (f.mode == "break" && (running || paused)) "বিরতি" else "পড়ার টাইমার", C.coral)
                    Text(
                        "আজ ${Bn.bn(if (f.doneDay == LocalDate.now().toString()) f.doneCount else 0)}টা সেশন শেষ",
                        color = C.soft, fontSize = 13.sp,
                    )
                }
                if (!running && !paused) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(25, 45, 60).forEach { m -> Pill(Bn.bn(m), preset == m) { preset = m } }
                }
            }
            Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                Ring(
                    if (running || paused) 1f - left.toFloat() / total else 1f, Modifier.size(190.dp), 12.dp,
                    if (f.mode == "break") Brush.linearGradient(listOf(C.lime, Color(0xFF4DE8A0))) else C.coralGrad,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (running || paused) mmss(left) else mmss(preset * 60_000L), color = C.text, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                    Text(if (running) "মন দিয়ে পড়ো…" else if (paused) "থেমে আছে" else "শুরু করতে চাপো", color = C.soft, fontSize = 13.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    running -> { GhostButton("থামাও", Modifier.weight(1f)) { Focuser.pause(app) }; GhostButton("বাতিল", Modifier.weight(1f)) { Focuser.stop(app) } }
                    paused -> { GradButton("চালাও", Modifier.weight(1f), coral = true) { Focuser.resume(app) }; GhostButton("বাতিল", Modifier.weight(1f)) { Focuser.stop(app) } }
                    else -> GradButton("${Bn.bn(preset)} মিনিট পড়া শুরু", Modifier.fillMaxWidth(), coral = true, icon = androidx.compose.material.icons.Icons.Rounded.PlayArrow) {
                        Focuser.start(app, preset)
                        val s = app.store.value.settings
                        app.voice.speak("চলো শুরু করি! ${Bn.bn(preset)} মিনিট মন দিয়ে পড়ো, আমি সময় দেখছি।", s.pitch, s.rate)
                    }
                }
            }
        }

        SectionTitle("আজকের অভ্যাস")
        if (db.habits.isEmpty()) {
            Text("কিছু অভ্যাস যোগ করো — প্রতিদিন টিক দিলে ধারা (streak) বাড়বে।", color = C.soft, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("সাধারণগুলো যোগ করো") {
                    listOf("পানি খাওয়া" to "water", "পড়াশোনা" to "book", "নামাজ" to "prayer", "ব্যায়াম" to "run").forEach { (n, i) -> app.store.addHabit(n, i) }
                }
            }
        }
        val days = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
        db.habits.forEach { h ->
            val done = HabitStats.doneToday(h)
            Glass(Modifier.fillMaxWidth().padding(bottom = 10.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(MiuIcons.habit(h.icon), C.lime, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.name, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(androidx.compose.material.icons.Icons.Rounded.LocalFireDepartment, null, tint = C.coral, modifier = Modifier.size(14.dp)); Text(" ${Bn.bn(HabitStats.streak(h))} দিনের ধারা", color = C.soft, fontSize = 12.sp) }
                    }
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .then(if (done) Modifier.background(Brush.linearGradient(listOf(C.lime, Color(0xFF4DE8A0)))) else Modifier.border(2.dp, C.lime.copy(alpha = 0.6f), CircleShape))
                            .clickable { app.store.toggleHabitToday(h.id) },
                        contentAlignment = Alignment.Center,
                    ) { if (done) Icon(Icons.Filled.Check, "হয়েছে", tint = C.navy) }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    days.forEach { d ->
                        val on = d.toString() in h.days
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(if (on) C.lime else Color(0x22FFFFFF)))
                            Text(Bn.WEEK[d.dayOfWeek]!!.take(1), color = C.soft, fontSize = 10.sp)
                        }
                    }
                    Text("মুছো", color = C.soft, fontSize = 11.sp, modifier = Modifier.clickable { app.store.removeHabit(h.id) })
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        AddBox("নতুন অভ্যাস… (যেমন: ইংরেজি শব্দ শেখা)") { app.store.addHabit(it) }

        SectionTitle("এই সপ্তাহের রিপোর্ট")
        WeeklyReport(db)

        SectionTitle("মিউ-এর সাজ")
        Wardrobe(app, db)
    }
}

@Composable
private fun WeeklyReport(db: com.shsakib.miu.data.Db) {
    val days = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
    val focus = days.map { d -> db.focusLog.count { it == d.toString() } }
    val habits = days.map { d -> db.habits.count { d.toString() in it.days } }
    val moods = days.map { d -> db.moods.firstOrNull { it.day == d.toString() }?.score }
    val weekStart = days.first()
    val spent = db.expenses.filter { !com.shsakib.miu.brain.BanglaTime.fromMillis(it.at).toLocalDate().isBefore(weekStart) }.sumOf { it.amount }
    val maxBar = maxOf(1, (focus.zip(habits) { a, b -> a + b }).maxOrNull() ?: 1)
    Glass(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("পড়ার সেশন", Bn.bn(focus.sum()), C.coral)
            Stat("অভ্যাস পূরণ", Bn.bn(habits.sum()), C.lime)
            Stat("খরচ", "৳" + Bn.bn(spent), C.cyan)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            days.forEachIndexed { i, d ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom, modifier = Modifier.weight(1f)) {
                    moods[i]?.let { m -> Icon(moodIcon(m), null, tint = moodColor(m), modifier = Modifier.size(16.dp)) }
                    Spacer(Modifier.height(4.dp))
                    val hH = (70f * habits[i] / maxBar).coerceAtLeast(if (habits[i] > 0) 6f else 0f)
                    val fH = (70f * focus[i] / maxBar).coerceAtLeast(if (focus[i] > 0) 6f else 0f)
                    Box(Modifier.width(14.dp).height(fH.dp).clip(RoundedCornerShape(5.dp)).background(C.coralGrad))
                    Box(Modifier.width(14.dp).height(hH.dp).clip(RoundedCornerShape(5.dp)).background(Brush.linearGradient(listOf(C.lime, Color(0xFF4DE8A0)))))
                    if (fH == 0f && hH == 0f) Box(Modifier.width(14.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x22FFFFFF)))
                    Text(Bn.WEEK[d.dayOfWeek]!!.take(1), color = C.soft, fontSize = 10.sp)
                }
            }
        }
        Text("কমলা = পড়া, সবুজ = অভ্যাস, মুখ = সেদিনের মন", color = C.soft, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color) {
    Column {
        Text(value, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = C.soft, fontSize = 12.sp)
    }
}

fun moodIcon(score: Int) = when (score) {
    1 -> androidx.compose.material.icons.Icons.Rounded.SentimentVeryDissatisfied
    2 -> androidx.compose.material.icons.Icons.Rounded.SentimentDissatisfied
    3 -> androidx.compose.material.icons.Icons.Rounded.SentimentNeutral
    4 -> androidx.compose.material.icons.Icons.Rounded.SentimentSatisfied
    else -> androidx.compose.material.icons.Icons.Rounded.SentimentVerySatisfied
}

fun moodColor(score: Int) = when (score) { 1 -> Color(0xFFFF6B6B); 2 -> Color(0xFFFFA36B); 3 -> Color(0xFFFFD36B); 4 -> Color(0xFF9BE15D); else -> Color(0xFF4DE8A0) }

/** Outfits unlock as you keep your habits and study. */
@Composable
private fun Wardrobe(app: MiuApp, db: com.shsakib.miu.data.Db) {
    val points = db.habits.sumOf { it.days.size } + db.focusLog.size
    val items = listOf(Triple("none", "কিছু না", 0), Triple("bow", "ফিতা", 0), Triple("glasses", "চশমা", 5), Triple("hat", "টুপি", 15), Triple("headphones", "হেডফোন", 30))
    Glass(Modifier.fillMaxWidth()) {
        Text("অভ্যাস আর পড়া পূরণ করলে নতুন সাজ খোলে। তোমার পয়েন্ট: ${Bn.bn(points)}", color = C.soft, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (id, name, need) ->
                val open = points >= need
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (db.settings.outfit == id) C.grad else Brush.linearGradient(listOf(C.card, C.card)))
                        .clickable(enabled = open) { app.store.setSettings { it.copy(outfit = id) } }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(52.dp)) {
                        CatView(com.shsakib.miu.brain.Feel.NORMAL, Act.IDLE, 0f, Modifier.fillMaxSize(), body = false, glow = false, look = db.settings.look().copy(outfit = id))
                        if (!open) Box(Modifier.fillMaxSize().background(Color(0xAA070B1E)), contentAlignment = Alignment.Center) {
                            Icon(androidx.compose.material.icons.Icons.Rounded.Lock, null, tint = C.soft, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(name, color = if (db.settings.outfit == id) C.navy else C.text, fontSize = 11.sp)
                    if (!open) Text(Bn.bn(need), color = C.soft, fontSize = 10.sp)
                }
            }
        }
    }
}
