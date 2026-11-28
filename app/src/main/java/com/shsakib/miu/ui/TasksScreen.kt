package com.shsakib.miu.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.MiuApp
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.brain.BanglaTime
import com.shsakib.miu.brain.Rules

@Composable
fun TasksScreen(app: MiuApp) {
    val db by app.store.db.collectAsState()
    val ctx = LocalContext.current
    val now = System.currentTimeMillis()
    val upcoming = db.reminders.filter { !it.done && it.at > now }.sortedBy { it.at }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp)) {
        item {
            Section("রিমাইন্ডার ও অ্যালার্ম", "ফোন বন্ধ না থাকলে, গ্যাজেট ছাড়াও বাজবে") {
                if (upcoming.isEmpty()) Text("এখন কিছু সেট করা নেই", color = C.soft, modifier = Modifier.padding(top = 6.dp))
                upcoming.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text((if (r.alarm) "⏰ " else "🔔 ") + r.title, fontSize = 16.sp)
                            Text(BanglaTime.say(r.at), fontSize = 13.sp, color = C.soft)
                        }
                        IconButton(onClick = { Alarms.cancel(ctx, r.id); app.store.removeReminder(r.id) }) { Icon(Icons.Filled.Delete, "মুছো", tint = C.soft) }
                    }
                }
                AddField("যেমন: কাল সকাল ১০টায় স্কুল") { s ->
                    val at = BanglaTime.parse(s)
                    if (at == null) Toast.makeText(ctx, "সময়টা বুঝিনি — যেমন লেখো “রাত ৯টায় পড়তে বসা”", Toast.LENGTH_LONG).show()
                    else {
                        val alarm = s.contains("অ্যালার্ম") || s.contains("এলার্ম")
                        val r = app.store.addReminder(if (alarm) "অ্যালার্ম" else Rules.title(s), BanglaTime.toMillis(at), alarm)
                        Alarms.schedule(ctx, r)
                        Toast.makeText(ctx, "সেট হলো: ${BanglaTime.say(at)}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        item {
            Section("কাজের তালিকা") {
                db.tasks.sortedBy { it.done }.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(t.done, { app.store.toggleTask(t.id) })
                        Text(t.text, Modifier.weight(1f), textDecoration = if (t.done) TextDecoration.LineThrough else null, color = if (t.done) C.soft else C.ink)
                        IconButton(onClick = { app.store.removeTask(t.id) }) { Icon(Icons.Filled.Delete, "মুছো", tint = C.soft) }
                    }
                }
                AddField("নতুন কাজ…") { app.store.addTask(it) }
            }
        }
        item {
            Section("নোট") {
                db.notes.asReversed().forEach { n ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text(n.text, fontSize = 16.sp)
                            Text(BanglaTime.say(n.at), fontSize = 12.sp, color = C.soft)
                        }
                        IconButton(onClick = { app.store.removeNote(n.id) }) { Icon(Icons.Filled.Delete, "মুছো", tint = C.soft) }
                    }
                }
                AddField("নতুন নোট…") { app.store.addNote(it) }
            }
        }
    }
}
