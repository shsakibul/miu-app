package com.shsakib.miu.ui

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.BuildConfigLite
import com.shsakib.miu.MiuApp
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.brain.BrainState
import com.shsakib.miu.brain.Models

@Composable
fun SettingsScreen(app: MiuApp, onImport: () -> Unit) {
    val ctx = LocalContext.current
    val db by app.store.db.collectAsState()
    val prog by app.models.progress.collectAsState()
    val importing by app.models.importing.collectAsState()
    val tick = app.models.tick.collectAsState().value
    val brain by app.brain.state.collectAsState()
    val s = db.settings
    if (tick < 0) return

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp)) {
        item {
            Section(
                "মিউ-এর মাথা (AI মডেল)",
                "একবার WiFi দিয়ে নামালেই চলবে — তারপর ইন্টারনেট ছাড়াই, চিরকাল ফ্রি। ফোনে খালি জায়গা: ${Bn.bn((app.models.freeSpaceMb() / 1000.0).let { "%.1f".format(it) })} GB",
            ) {
                Text(
                    when (val b = brain) {
                        is BrainState.Ready -> "✓ চালু আছে (${if (b.gpu) "GPU — দ্রুত" else "CPU"})"
                        BrainState.Loading -> "চালু হচ্ছে…"
                        is BrainState.Error -> "চালু হয়নি: ${b.msg.take(120)}"
                        BrainState.NoModel -> "কোনো মডেল নেই"
                    },
                    color = if (brain is BrainState.Ready) C.coralDark else C.soft, modifier = Modifier.padding(vertical = 6.dp),
                )
                Models.list.forEach { m ->
                    val ready = app.models.isReady(m)
                    val dl = app.models.downloading(m)
                    val p = prog[m.id]
                    val selected = s.modelId == m.id
                    Card(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = if (selected && ready) C.mint else C.bg),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(m.name + if (m.sizeMb > 0) "  ·  ${Bn.bn((m.sizeMb / 1000.0).let { "%.1f".format(it) })} GB" else "", fontWeight = FontWeight.Bold)
                            Text(m.desc, fontSize = 13.sp, color = C.soft)
                            if (dl && p != null && p.total > 0) {
                                LinearProgressIndicator(progress = { p.done.toFloat() / p.total }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), color = C.coral)
                                Text("${p.status}  ${Bn.bn((p.done * 100 / p.total).toInt())}%  (${Bn.bn((p.done / 1_000_000).toInt())} / ${Bn.bn((p.total / 1_000_000).toInt())} MB)", fontSize = 12.sp)
                            } else if (p != null) Text(p.status, fontSize = 12.sp, color = C.coralDark)
                            if (m.id == "custom" && importing != null) {
                                LinearProgressIndicator(progress = { importing ?: 0f }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                when {
                                    dl -> OutlinedButton(onClick = { app.models.cancel(m) }) { Text("বাতিল") }
                                    ready && selected -> Text("✓ এটাই চলছে", color = C.coralDark, modifier = Modifier.padding(8.dp))
                                    ready -> Button(onClick = {
                                        app.store.setSettings { it.copy(modelId = m.id) }; app.miu.bootBrain(force = true)
                                    }) { Text("এটা ব্যবহার করো") }
                                    m.id == "custom" -> Button(onClick = onImport) { Text("ফাইল বেছে নাও") }
                                    else -> Button(onClick = {
                                        app.store.setSettings { it.copy(modelId = m.id) }; app.models.download(m)
                                    }) { Text("নামাও") }
                                }
                                if (ready) TextButton(onClick = {
                                    app.models.delete(m); if (selected) app.miu.bootBrain(force = true)
                                }) { Text("মুছে ফেলো", color = C.soft) }
                            }
                        }
                    }
                }
                ToggleRow("মোবাইল ডেটাতেও নামাও", "বন্ধ থাকলে শুধু WiFi-তে নামবে", s.allowMobileData) { v -> app.store.setSettings { it.copy(allowMobileData = v) } }
                ToggleRow("GPU ব্যবহার করো (দ্রুত)", "সমস্যা হলে বন্ধ করে দেখো", s.useGpu) { v -> app.store.setSettings { it.copy(useGpu = v) }; app.miu.bootBrain(force = true) }
                OutlinedTextField(
                    s.hfToken, { v -> app.store.setSettings { it.copy(hfToken = v) } },
                    label = { Text("Hugging Face টোকেন (দরকার হলে)") },
                    supportingText = { Text("সাধারণত লাগে না। ডাউনলোড ‘অনুমতি লাগবে’ বললে huggingface.co থেকে ফ্রি টোকেন বানিয়ে এখানে দাও।") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, shape = RoundedCornerShape(16.dp),
                )
            }
        }
        item {
            Section("মিউ-এর কণ্ঠ") {
                if (!app.voice.bengaliOk) {
                    Text("ফোনে বাংলা কণ্ঠ পাওয়া যায়নি। নিচে চাপ দিয়ে Google-এর বাংলা ভয়েস নামাও।", color = C.coralDark, fontSize = 13.sp)
                    OutlinedButton(onClick = {
                        runCatching { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) { Text("বাংলা ভয়েস নামাও") }
                }
                Text("গলার মিষ্টতা (পিচ): ${Bn.bn("%.2f".format(s.pitch))}", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                Slider(s.pitch, { v -> app.store.setSettings { it.copy(pitch = v) } }, valueRange = 0.8f..1.7f)
                Text("কথার গতি: ${Bn.bn("%.2f".format(s.rate))}", fontSize = 14.sp)
                Slider(s.rate, { v -> app.store.setSettings { it.copy(rate = v) } }, valueRange = 0.6f..1.5f)
                Button(onClick = {
                    val call = db.profile.callMe.ifBlank { db.profile.name.ifBlank { "বন্ধু" } }
                    app.voice.stop(); app.voice.speak("হ্যালো $call! আমি মিউ। তোমার সাথে গল্প করতে আমার খুব ভালো লাগে।", s.pitch, s.rate)
                }) { Text("শুনে দেখো") }
            }
        }
        item {
            Section("অনুমতি", "অ্যালার্ম ঠিকমতো বাজার জন্য") {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) {
                    OutlinedButton(onClick = {
                        runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }, modifier = Modifier.padding(top = 6.dp)) { Text("লক স্ক্রিনে অ্যালার্ম দেখানোর অনুমতি দাও") }
                }
                if (!Alarms.canExact(ctx) && Build.VERSION.SDK_INT >= 31) {
                    OutlinedButton(onClick = {
                        runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }, modifier = Modifier.padding(top = 6.dp)) { Text("ঠিক সময়ে অ্যালার্মের অনুমতি দাও") }
                }
                OutlinedButton(onClick = {
                    runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, modifier = Modifier.padding(top = 6.dp)) { Text("ব্যাটারি সেভার থেকে মিউকে বাদ দাও") }
                Text("কিছু ফোনে (Xiaomi, Oppo, Vivo, Realme) ব্যাটারি সেটিংসে মিউকে ‘No restrictions’ করে দিলে অ্যালার্ম নিশ্চিত বাজবে।", fontSize = 12.sp, color = C.soft, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Section("অন্যান্য") {
                OutlinedButton(onClick = { app.store.clearChats(); app.miu.resetConversation() }) { Text("কথোপকথন মুছে ফেলো") }
                Text("মিউ ${BuildConfigLite.version(ctx)} · SH Studio\nAI: ওপেন-সোর্স মডেল, পুরোটা তোমার ফোনেই চলে — তোমার কথা কোথাও যায় না।", fontSize = 12.sp, color = C.soft, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(sub, fontSize = 12.sp, color = C.soft)
        }
        Switch(value, onChange, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = C.coral))
    }
}

