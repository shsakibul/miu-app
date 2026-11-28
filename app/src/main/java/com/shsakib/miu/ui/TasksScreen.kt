package com.shsakib.miu.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.MiuApp
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.brain.Rules
import java.time.LocalDate

@Composable
fun TasksScreen(app: MiuApp) {
    val db by app.store.db.collectAsState()
    val ctx = LocalContext.current
    var seg by rememberSaveable { mutableIntStateOf(0) }
    val now = System.currentTimeMillis()

    Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Label("তোমার দিন")
            Text("কাজ ও মনে রাখা", color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.size(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("রিমাইন্ডার", "কাজ", "নোট", "কাউন্টডাউন", "খরচ").forEachIndexed { i, s -> Pill(s, seg == i) { seg = i } }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (seg) {
                0 -> {
                    item {
                        AddBox("যেমন: প্রতিদিন রাত ১০টায় পড়তে বসা") { s ->
                            val at = BanglaTime.parse(s)
                            if (at == null) Toast.makeText(ctx, "সময়টা বুঝিনি — যেমন লেখো “রাত ৯টায় পড়তে বসা”", Toast.LENGTH_LONG).show()
                            else {
                                val alarm = s.contains("অ্যালার্ম") || s.contains("এলার্ম")
                                val r = app.store.addReminder(if (alarm) "অ্যালার্ম" else Rules.title(s), BanglaTime.toMillis(at), alarm, repeat = Rules.repeatOf(s))
                                Alarms.schedule(ctx, r)
                                Toast.makeText(ctx, "সেট হলো: ${BanglaTime.say(at)}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    val up = db.reminders.filter { !it.done && it.at > now && it.kind in listOf("remind", "alarm") }.sortedBy { it.at }
                    if (up.isEmpty()) item { Empty("এখন কোনো রিমাইন্ডার নেই। মিউকে বলো: “কাল সকাল ৭টায় ডেকে দিও”") }
                    items(up, key = { it.id }) { r ->
                        Row2(
                            icon = if (r.alarm) MiuIcons.action("alarm") else MiuIcons.action("remind"),
                            title = r.title,
                            sub = BanglaTime.say(r.at) + when (r.repeat) { "daily" -> " · প্রতিদিন"; "weekly" -> " · প্রতি সপ্তাহে"; else -> "" },
                            onDelete = { Alarms.remove(ctx, r.id) },
                        )
                    }
                }
                1 -> {
                    item { AddBox("নতুন কাজ…") { app.store.addTask(it) } }
                    val tasks = db.tasks.sortedBy { it.done }
                    if (tasks.isEmpty()) item { Empty("কাজের তালিকা খালি। মিউকে বলো: “কাজের তালিকায় যোগ করো গণিত বাড়ির কাজ”") }
                    items(tasks, key = { it.id }) { t ->
                        Glass(Modifier.fillMaxWidth(), padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(28.dp).clip(CircleShape).then(if (t.done) Modifier.background(C.grad) else Modifier.border(2.dp, C.cyan.copy(alpha = 0.6f), CircleShape))
                                        .clickable { app.store.toggleTask(t.id) },
                                    contentAlignment = Alignment.Center,
                                ) { if (t.done) Icon(Icons.Filled.Check, null, tint = C.navy, modifier = Modifier.size(18.dp)) }
                                Spacer(Modifier.width(12.dp))
                                Text(t.text, Modifier.weight(1f), color = if (t.done) C.soft else C.text, fontSize = 16.sp,
                                    textDecoration = if (t.done) TextDecoration.LineThrough else null)
                                Del { app.store.removeTask(t.id) }
                            }
                        }
                    }
                }
                2 -> {
                    item { AddBox("নতুন নোট…") { app.store.addNote(it) } }
                    if (db.notes.isEmpty()) item { Empty("কোনো নোট নেই। মিউকে বলো: “লিখে রাখো, রবিবার গণিত পরীক্ষা”") }
                    items(db.notes.asReversed(), key = { it.id }) { n -> Row2(MiuIcons.action("note"), n.text, BanglaTime.say(n.at)) { app.store.removeNote(n.id) } }
                }
                4 -> {
                    item {
                        AddBox("যেমন: ৫০ রিকশা ভাড়া") { s ->
                            val amount = Bn.ascii(s).filter { it.isDigit() }.take(7).toIntOrNull()
                            if (amount == null) Toast.makeText(ctx, "টাকার পরিমাণ লেখো, যেমন “৫০ রিকশা ভাড়া”", Toast.LENGTH_LONG).show()
                            else app.store.addExpense(amount, Bn.ascii(s).replace(Regex("[0-9]+|টাকা|tk", RegexOption.IGNORE_CASE), "").trim().ifBlank { "খরচ" })
                        }
                    }
                    val today0 = LocalDate.now()
                    val month = db.expenses.filter { BanglaTime.fromMillis(it.at).toLocalDate().let { d -> d.year == today0.year && d.monthValue == today0.monthValue } }
                    item {
                        Glass(Modifier.fillMaxWidth()) {
                            Label("এই মাসের খরচ", C.coral)
                            Text("৳ ${Bn.bn(month.sumOf { it.amount })}", color = C.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                            Text("আজ ৳ ${Bn.bn(month.filter { BanglaTime.fromMillis(it.at).toLocalDate() == today0 }.sumOf { it.amount })}", color = C.soft, fontSize = 13.sp)
                        }
                    }
                    if (db.expenses.isEmpty()) item { Empty("মিউকে বলো: “আজ রিকশায় ৫০ টাকা গেল” — হিসাব রেখে দেবে।") }
                    items(db.expenses.asReversed().take(100), key = { it.id }) { e ->
                        Row2(MiuIcons.action("money"), "৳ ${Bn.bn(e.amount)} · ${e.what}", BanglaTime.say(e.at)) { app.store.removeExpense(e.id) }
                    }
                }
                else -> {
                    item {
                        AddBox("যেমন: গণিত পরীক্ষা ১৫ ডিসেম্বর") { s ->
                            val at = BanglaTime.parse(s)
                            if (at == null) Toast.makeText(ctx, "তারিখটা বুঝিনি — যেমন “গণিত পরীক্ষা ১৫ ডিসেম্বর”", Toast.LENGTH_LONG).show()
                            else app.store.addCountdown(Rules.title(s).replace(Regex("[০-৯\\d]+\\s*\\S*বর|তারিখ"), "").trim().ifBlank { s }, at.toLocalDate().toEpochDay())
                        }
                    }
                    val today = LocalDate.now().toEpochDay()
                    val cds = db.countdowns.sortedBy { it.day }
                    if (cds.isEmpty()) item { Empty("পরীক্ষা বা বিশেষ দিনের কাউন্টডাউন রাখো।") }
                    items(cds, key = { it.id }) { c ->
                        val d = (c.day - today).toInt()
                        Row2(MiuIcons.action("countdown"), c.title, if (d > 0) "আর ${Bn.bn(d)} দিন বাকি" else if (d == 0) "আজই!" else "শেষ হয়ে গেছে") { app.store.removeCountdown(c.id) }
                    }
                }
            }
        }
    }
}

@Composable
fun AddBox(hint: String, onAdd: (String) -> Unit) {
    var v by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(v, { v = it }, placeholder = { Text(hint, fontSize = 14.sp) }, modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(18.dp), colors = fieldColors(), singleLine = true)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(50.dp).clip(CircleShape).background(C.grad).clickable { if (v.isNotBlank()) { onAdd(v.trim()); v = "" } }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, "যোগ করো", tint = C.navy)
        }
    }
}

@Composable
fun Row2(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onDelete: () -> Unit) {
    Glass(Modifier.fillMaxWidth(), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, C.cyan, 40.dp, 20.dp, 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(sub, color = C.cyan, fontSize = 12.sp)
            }
            Del(onDelete)
        }
    }
}

@Composable
fun Del(onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Delete, "মুছো", tint = C.soft, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun Empty(text: String) = Text(text, color = C.soft, fontSize = 14.sp, modifier = Modifier.padding(vertical = 18.dp, horizontal = 4.dp))
