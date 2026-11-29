package com.shsakib.miu.ui

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.BuildConfigLite
import com.shsakib.miu.MiuApp
import com.shsakib.miu.R
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.brain.Cities
import com.shsakib.miu.brain.Prayer
import com.shsakib.miu.data.look
import androidx.compose.foundation.border
import kotlinx.coroutines.launch

@Composable
fun MeScreen(app: MiuApp, ui: UiActions, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val db by app.store.db.collectAsState()
    val s = db.settings
    val scope = rememberCoroutineScope()
    fun toast(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 30.dp)) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(C.card2).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.ArrowBack, "ফিরে যাও", tint = C.text)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Label("আমি ও মিউ")
                Text("সেটিংস", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }

        // ---------- appearance ----------
        SectionTitle("মিউ-এর চেহারা")
        Glass(Modifier.fillMaxWidth()) {
            CatView(com.shsakib.miu.brain.Feel.NORMAL, Act.IDLE, 0f, Modifier.fillMaxWidth().height(190.dp), look = s.look())
            Text("রং", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Palettes.all.forEach { (id, pal) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { app.store.setSettings { it.copy(catColor = id) } }) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(pal.head[1]), androidx.compose.ui.graphics.Color(pal.head[3]))))
                                .border(if (s.catColor == id) 3.dp else 1.dp, if (s.catColor == id) C.cyan else C.line, CircleShape),
                        )
                        Text(Palettes.names[id].orEmpty(), color = C.soft, fontSize = 11.sp)
                    }
                }
            }
            LookRow("চোখ", Palettes.eyeNames, s.eyeStyle) { v -> app.store.setSettings { it.copy(eyeStyle = v) } }
            LookRow("নাক", Palettes.noseNames, s.noseStyle) { v -> app.store.setSettings { it.copy(noseStyle = v) } }
            LookRow("মুখ", Palettes.mouthNames, s.mouthStyle) { v -> app.store.setSettings { it.copy(mouthStyle = v) } }
            Text("সাজ (টুপি, চশমা…) পাওয়া যায় “অভ্যাস” পেজে।", color = C.soft, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }

        // ---------- profile & skills ----------
        var name by remember { mutableStateOf(db.profile.name) }
        var call by remember { mutableStateOf(db.profile.callMe) }
        var about by remember { mutableStateOf(db.profile.about) }
        var rules by remember { mutableStateOf(db.profile.rules) }
        SectionTitle("আমার পরিচয় ও মিউ-এর নিয়ম")
        Glass(Modifier.fillMaxWidth()) {
            Field(name, { name = it }, "আমার নাম")
            Field(call, { call = it }, "মিউ আমাকে কী বলে ডাকবে")
            Field(about, { about = it }, "আমার সম্পর্কে", minLines = 3, hint = "যেমন: আমি দশম শ্রেণিতে পড়ি। সকাল ১০টায় স্কুল।")
            Field(rules, { rules = it }, "মিউ-এর নিয়ম (স্কিল)", minLines = 4, hint = "যেমন: রাত ১১টার পর ঘুমাতে বলবে…")
            GradButton("সেভ করো", Modifier.fillMaxWidth().padding(top = 12.dp)) {
                app.store.setProfile(db.profile.copy(name = name.trim(), callMe = call.trim(), about = about.trim(), rules = rules.trim()))
                toast("সেভ হলো")
            }
        }

        SectionTitle("মিউ যা মনে রেখেছে")
        Glass(Modifier.fillMaxWidth()) {
            if (db.facts.isEmpty()) Text("এখনো কিছু নেই। কথার মাঝে মিউ নিজেই শিখবে।", color = C.soft, fontSize = 14.sp)
            db.facts.asReversed().forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("• " + f.text, Modifier.weight(1f), color = C.text, fontSize = 14.sp)
                    Del { app.store.removeFact(f.id) }
                }
            }
        }

        // ---------- AI keys ----------
        SectionTitle("মিউ-এর মস্তিষ্ক (AI কী)")
        BrainKeys(app)

        SectionTitle("মিউ-এর স্মৃতির ডায়েরি")
        Glass(Modifier.fillMaxWidth()) {
            if (db.memories.isEmpty()) Text("কথা বলতে থাকো — মিউ নিজেই দিনের গুরুত্বপূর্ণ কথা লিখে রাখবে, কখনো ভুলবে না।", color = C.soft, fontSize = 13.sp)
            db.memories.asReversed().take(30).forEach { m ->
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(m.day, color = C.cyan, fontSize = 11.sp)
                        Text(m.text, color = C.text, fontSize = 13.sp)
                    }
                    Del { app.store.removeMemory(m.id) }
                }
            }
        }

        // ---------- voice ----------
        SectionTitle("মিউ-এর কণ্ঠ")
        Glass(Modifier.fillMaxWidth()) {
            val voices = remember { app.voice.voices() }
            if (!app.voice.bengaliOk || voices.isEmpty()) {
                Text("ফোনে বাংলা কণ্ঠ পাওয়া যায়নি। Google-এর বাংলা ভয়েস নামাও।", color = C.coral, fontSize = 13.sp)
                GhostButton("বাংলা ভয়েস নামাও", Modifier.padding(top = 8.dp)) {
                    runCatching { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            } else {
                Text("পছন্দের কণ্ঠে চাপ দিয়ে শুনে দেখো (মেয়ে কণ্ঠ বেছে নাও):", color = C.soft, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    voices.forEach { v ->
                        Pill(v.label, s.voiceName == v.name) {
                            app.store.setSettings { it.copy(voiceName = v.name) }
                            app.voice.stop(); app.voice.applyVoice(v.name)
                            app.voice.speak("হ্যালো! আমি মিউ। এই কণ্ঠটা কেমন লাগছে?", s.pitch, s.rate)
                        }
                    }
                }
                Text("কিছু কণ্ঠ প্রথমবার শুনতে ইন্টারনেট লাগতে পারে। আরও কণ্ঠ পেতে ফোনের Settings → Text-to-speech → Google → বাংলা ভাষার ভয়েস নামাও।", color = C.soft, fontSize = 11.sp)
            }
            Text("গলার মিষ্টতা: ${Bn.bn("%.2f".format(s.pitch))}", color = C.text, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
            Slider(s.pitch, { v -> app.store.setSettings { it.copy(pitch = v) } }, valueRange = 0.8f..1.7f, colors = sliderColors())
            Text("কথার গতি: ${Bn.bn("%.2f".format(s.rate))}", color = C.text, fontSize = 14.sp)
            Slider(s.rate, { v -> app.store.setSettings { it.copy(rate = v) } }, valueRange = 0.6f..1.5f, colors = sliderColors())
            GhostButton("শুনে দেখো") {
                val c = db.profile.callMe.ifBlank { db.profile.name.ifBlank { "বন্ধু" } }
                app.voice.stop(); app.voice.speak("হ্যালো $c! আমি মিউ। তোমার সাথে গল্প করতে আমার খুব ভালো লাগে।", s.pitch, s.rate)
            }
        }

        // ---------- wake word ----------
        SectionTitle("“শোনো মিউ” — অ্যাপ ছাড়াই ডাকো")
        Glass(Modifier.fillMaxWidth()) {
            Toggle("সবসময় শুনবে", "অন্য অ্যাপে বা হোম স্ক্রিনে থাকলেও “শোনো মিউ” বললেই মিউ স্ক্রিনে চলে আসবে", s.wakeEnabled) { ui.setWake(it) }
            val canOverlay = Build.VERSION.SDK_INT < 23 || AndroidSettings.canDrawOverlays(ctx)
            if (!canOverlay) GhostButton("অন্য অ্যাপের ওপর দেখানোর অনুমতি দাও", Modifier.padding(top = 10.dp)) { ui.askOverlay() }
            Text(
                "• নোটিফিকেশনে “মিউ শুনছে” থাকবে, চার্জ কিছুটা বেশি খরচ হবে।\n• ফোন রিস্টার্ট দিলে একবার মিউ খুলো।\n• Xiaomi/Oppo/Vivo/Samsung-এ ব্যাটারি সেটিংসে মিউকে “Unrestricted” করো।\n• ভাসমান মিউকে টেনে সরানো যায়, চেপে ধরলে লুকায়।",
                color = C.soft, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
            )
        }

        // ---------- morning ----------
        SectionTitle("সকালের শুভেচ্ছা")
        Glass(Modifier.fillMaxWidth()) {
            Toggle("প্রতিদিন সকালে", "তারিখ, আবহাওয়া আর আজকের কাজ বলে দেবে", s.morningEnabled) { on ->
                app.store.setSettings { it.copy(morningEnabled = on) }; Alarms.ensureMorning(ctx)
            }
            if (s.morningEnabled) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5 to 30, 6 to 0, 6 to 30, 7 to 0, 7 to 30, 8 to 0, 9 to 0).forEach { (h, m) ->
                    Pill("${Bn.bn(h)}:${Bn.bn("%02d".format(m))}", s.morningHour == h && s.morningMinute == m) {
                        app.store.setSettings { it.copy(morningHour = h, morningMinute = m) }; Alarms.ensureMorning(ctx)
                    }
                }
            }
        }

        // ---------- check-ins ----------
        SectionTitle("মিউ নিজে থেকে খোঁজ নেবে")
        Glass(Modifier.fillMaxWidth()) {
            Toggle("দিনে দুবার বার্তা", "দুপুরে আর রাতে মিউ খোঁজ নেবে — নোটিফিকেশন থেকেই উত্তর দেওয়া যাবে", s.checkinEnabled) { on ->
                app.store.setSettings { it.copy(checkinEnabled = on) }; Alarms.ensureCheckins(ctx)
            }
        }

        // ---------- water ----------
        SectionTitle("পানি খাওয়ার রিমাইন্ডার")
        Glass(Modifier.fillMaxWidth()) {
            Toggle("প্রতি ২ ঘণ্টায়", "সকাল ৯টা থেকে রাত ৯টা — নরম নোটিফিকেশন", s.waterEnabled) { on ->
                app.store.setSettings { it.copy(waterEnabled = on) }; Alarms.ensureWater(ctx)
            }
        }

        // ---------- prayer & place ----------
        SectionTitle("নামাজ ও এলাকা")
        Glass(Modifier.fillMaxWidth()) {
            Text("এলাকা: ${s.city}", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(Prayer.todayLine(s.lat, s.lon), color = C.soft, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("আমার এলাকা (GPS)", s.city == "আমার এলাকা") { ui.askLocation() }
                Cities.list.forEach { (n, la, lo) ->
                    Pill(n, s.city == n) {
                        app.store.setSettings { it.copy(city = n, lat = la, lon = lo) }
                        app.store.value.reminders.filter { it.kind == "prayer" }.forEach { Alarms.remove(ctx, it.id) }
                        Alarms.ensurePrayer(ctx)
                    }
                }
            }
            Toggle("নামাজের সময় মনে করাবে", "প্রতি ওয়াক্তে মিউ নরম সুরে ডাকবে", s.prayerEnabled) { on ->
                app.store.setSettings { it.copy(prayerEnabled = on) }; Alarms.ensurePrayer(ctx)
            }
        }

        // ---------- permissions ----------
        SectionTitle("অনুমতি")
        Glass(Modifier.fillMaxWidth()) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 33) GhostButton("নোটিফিকেশনের অনুমতি", Modifier.padding(bottom = 8.dp)) { ui.askNotif() }
            if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) GhostButton("লক স্ক্রিনে অ্যালার্ম দেখানো", Modifier.padding(bottom = 8.dp)) {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            if (Build.VERSION.SDK_INT >= 31 && !Alarms.canExact(ctx)) GhostButton("ঠিক সময়ে অ্যালার্ম", Modifier.padding(bottom = 8.dp)) {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            GhostButton("কন্ট্যাক্ট (মুখে বলে কল/WhatsApp)", Modifier.padding(bottom = 8.dp)) { ui.askContacts() }
            GhostButton("ব্যাটারি সেভার থেকে মিউকে বাদ দাও") {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            Text("হোম স্ক্রিনে মিউ-এর উইজেট যোগ করতে: হোম স্ক্রিনে চেপে ধরো → Widgets → মিউ।", color = C.soft, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }

        // ---------- backup ----------
        SectionTitle("ব্যাকআপ")
        Glass(Modifier.fillMaxWidth()) {
            Text("নোট, রিমাইন্ডার, অভ্যাস আর মিউ-এর স্মৃতি একটা ফাইলে রাখো। ফোন বদলালেও ফিরিয়ে আনা যাবে। (API কী ফাইলে থাকে না)", color = C.soft, fontSize = 13.sp)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradButton("ব্যাকআপ নাও", Modifier.weight(1f)) { ui.export() }
                GhostButton("ফিরিয়ে আনো", Modifier.weight(1f)) { ui.import() }
            }
        }

        SectionTitle("অন্যান্য")
        Glass(Modifier.fillMaxWidth()) {
            GhostButton("কথোপকথন মুছে ফেলো") { app.store.clearChats(); toast("মুছে ফেলা হলো") }
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.miu_logo), null, Modifier.size(40.dp))
                Spacer(Modifier.width(10.dp))
                Text("মিউ ${BuildConfigLite.version(ctx)} · SH Studio", color = C.soft, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun BrainKeys(app: MiuApp) {
    val db by app.store.db.collectAsState()
    val s = db.settings
    Text("যত বেশি কী দেবে, মিউ তত বেশি কথা বলতে পারবে। একটার দিনের সীমা শেষ হলে নিজে থেকেই পরেরটায় চলে যাবে। কী কপি করে ফিরে এলেই নিজে বসে যায়।", color = C.soft, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
    com.shsakib.miu.brain.Providers.all.forEachIndexed { i, p -> ProviderKeyCard(app, p, i) }
    Glass(Modifier.fillMaxWidth()) {
        Text("Gemini মডেল", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("দ্রুত (দিনে বেশি)", s.geminiModel.contains("lite")) { app.store.setSettings { it.copy(geminiModel = "gemini-flash-lite-latest") } }
            Pill("বেশি চালাক (দিনে কম)", !s.geminiModel.contains("lite")) { app.store.setSettings { it.copy(geminiModel = "gemini-flash-latest") } }
        }
        Text("কী শুধু তোমার ফোনেই থাকে। কাউকে দেবে না।", color = C.soft, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Field(v: String, on: (String) -> Unit, label: String, minLines: Int = 1, hint: String? = null) {
    OutlinedTextField(
        v, on, label = { Text(label) }, placeholder = hint?.let { { Text(it, fontSize = 13.sp) } },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp), minLines = minLines,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), colors = fieldColors(),
    )
}

@Composable
private fun LookRow(title: String, options: Map<String, String>, current: String, onPick: (String) -> Unit) {
    Text(title, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, name) -> Pill(name, current == id) { onPick(id) } }
    }
}

@Composable
fun Toggle(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = C.soft, fontSize = 12.sp)
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.cyan, checkedThumbColor = C.navy, uncheckedTrackColor = C.card, uncheckedBorderColor = C.line))
    }
}

@Composable
fun sliderColors() = SliderDefaults.colors(thumbColor = C.cyan, activeTrackColor = C.cyan, inactiveTrackColor = C.card)

