package com.shsakib.miu.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shsakib.miu.MiuApp

/** "স্কিল" page: who the owner is and the rules Miu must follow. */
@Composable
fun SkillsScreen(app: MiuApp) {
    val db by app.store.db.collectAsState()
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(db.profile.name) }
    var call by remember { mutableStateOf(db.profile.callMe) }
    var about by remember { mutableStateOf(db.profile.about) }
    var rules by remember { mutableStateOf(db.profile.rules) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp)) {
        item {
            Section("আমার পরিচয়", "মিউ এগুলো সবসময় মনে রাখবে") {
                OutlinedTextField(name, { name = it }, label = { Text("আমার নাম") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp))
                OutlinedTextField(call, { call = it }, label = { Text("মিউ আমাকে কী বলে ডাকবে") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp))
                OutlinedTextField(
                    about, { about = it }, label = { Text("আমার সম্পর্কে") },
                    placeholder = { Text("যেমন: আমি দশম শ্রেণিতে পড়ি। সকাল ১০টায় স্কুল। প্রিয় খেলা ক্রিকেট।") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 3, shape = RoundedCornerShape(16.dp),
                )
            }
        }
        item {
            Section("মিউ-এর নিয়ম (স্কিল)", "মিউ কীভাবে কথা বলবে, কী করবে — নিজের মতো লিখে দাও") {
                OutlinedTextField(
                    rules, { rules = it },
                    placeholder = { Text("যেমন:\n• রাত ১১টার পর ঘুমাতে বলবে\n• পড়ার সময় গল্প কম করবে\n• আমাকে ইংরেজি শব্দ শেখাবে") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 5, shape = RoundedCornerShape(16.dp),
                )
                Button(
                    onClick = {
                        app.store.setProfile(db.profile.copy(name = name.trim(), callMe = call.trim(), about = about.trim(), rules = rules.trim()))
                        app.miu.resetConversation()
                        Toast.makeText(ctx, "সেভ হলো! মিউ এখন থেকে এভাবেই চলবে", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) { Text("সেভ করো") }
            }
        }
        item {
            Section("মিউ যা মনে রেখেছে", "কথার মাঝে শেখা তথ্য — ভুল হলে মুছে দাও") {
                if (db.facts.isEmpty()) Text("এখনো কিছু নেই", color = C.soft, modifier = Modifier.padding(top = 6.dp))
                db.facts.asReversed().forEach { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("• " + f.text, Modifier.weight(1f))
                        IconButton(onClick = { app.store.removeFact(f.id); app.miu.resetConversation() }) { Icon(Icons.Filled.Delete, "মুছো", tint = C.soft) }
                    }
                }
                AddField("নতুন তথ্য যোগ করো…") { app.store.addFact(it); app.miu.resetConversation() }
            }
        }
    }
}
