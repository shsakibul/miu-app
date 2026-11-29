package com.shsakib.miu.ui

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.MiuApp
import com.shsakib.miu.R
import com.shsakib.miu.brain.Bn
import com.shsakib.miu.brain.Feel
import com.shsakib.miu.brain.Providers
import com.shsakib.miu.data.keyMap

/** First-run setup: welcome → about you → 5 AI keys (one per step) → permissions. */
@Composable
fun Onboarding(app: MiuApp, ui: UiActions) {
    val total = 3 + Providers.all.size
    val db by app.store.db.collectAsState()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(app.store.value.profile.name) }
    var call by rememberSaveable { mutableStateOf(app.store.value.profile.callMe) }
    var about by rememberSaveable { mutableStateOf(app.store.value.profile.about) }
    Column(
        Modifier.fillMaxSize().background(C.bgBrush).statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.Center) {
            repeat(total) { i -> Box(Modifier.padding(3.dp).size(if (i == step) 20.dp else 7.dp, 7.dp).clip(CircleShape).background(if (i <= step) C.cyan else C.card2)) }
        }
        when {
            step == 0 -> {
                Spacer(Modifier.height(16.dp))
                CatView(Feel.HAPPY, Act.IDLE, 0f, Modifier.fillMaxWidth().height(300.dp))
                Text("হ্যালো! আমি মিউ", color = C.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("তোমার ছোট্ট বাংলা AI বন্ধু। গল্প করি, মনে করিয়ে দিই, পড়ায় আর কাজে সাহায্য করি।", color = C.soft, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(30.dp))
                GradButton("শুরু করো", Modifier.fillMaxWidth()) { step = 1 }
            }
            step == 1 -> {
                Image(painterResource(R.drawable.miu_logo), null, Modifier.size(100.dp).padding(top = 12.dp))
                Text("তোমার পরিচয়", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Text("মিউ এগুলো সবসময় মনে রাখবে", color = C.soft, fontSize = 14.sp)
                OutlinedTextField(name, { name = it }, label = { Text("তোমার নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 16.dp), shape = RoundedCornerShape(16.dp), colors = fieldColors())
                OutlinedTextField(call, { call = it }, label = { Text("মিউ তোমাকে কী বলে ডাকবে") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp), colors = fieldColors())
                OutlinedTextField(about, { about = it }, label = { Text("তোমার সম্পর্কে (ঐচ্ছিক)") }, minLines = 3,
                    placeholder = { Text("যেমন: আমি ছাত্র, ভিডিও এডিটিংয়ের কাজ করি…", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp), colors = fieldColors())
                Spacer(Modifier.height(20.dp))
                GradButton("পরের ধাপ", Modifier.fillMaxWidth()) {
                    app.store.setProfile(app.store.value.profile.copy(name = name.trim(), callMe = call.trim(), about = about.trim()))
                    step = 2
                }
            }
            step in 2 until 2 + Providers.all.size -> {
                val i = step - 2
                val p = Providers.all[i]
                Text("মিউ-এর মস্তিষ্ক ${Bn.bn(i + 1)}/${Bn.bn(Providers.all.size)}", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Text(
                    if (i == 0) "একটা ফ্রি কী নিলেই মিউ কথা বলতে পারবে। বেশি কী দিলে একটার সীমা শেষ হলে আরেকটা দিয়ে চলবে।"
                    else "আরেকটা ফ্রি কী — এটা থাকলে আগেরটার সীমা শেষ হলেও মিউ থামবে না।",
                    color = C.soft, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp),
                )
                ProviderKeyCard(app, p, i, showSteps = true)
                Spacer(Modifier.height(10.dp))
                val has = db.settings.keyMap()[p.id].orEmpty().isNotBlank()
                GradButton(if (has) "পরের ধাপ" else "পরের ধাপ (এটা বাদ দাও)", Modifier.fillMaxWidth()) { step++ }
                Text("আগের ধাপ", color = C.soft, modifier = Modifier.padding(12.dp).clickable { step-- })
            }
            else -> {
                Text("কয়েকটা অনুমতি", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                Text("মিউ যেন শুনতে পারে, ঠিক সময়ে ডাকতে পারে, আর তোমার এলাকার নামাজ-আবহাওয়া জানে।", color = C.soft, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
                if (Build.VERSION.SDK_INT >= 33) PermRow(Icons.Rounded.Notifications, "নোটিফিকেশন") { ui.askNotif() }
                PermRow(Icons.Rounded.Mic, "মাইক্রোফোন") { ui.askMic() }
                PermRow(Icons.Rounded.LocationOn, "এলাকা (নামাজ ও আবহাওয়া)") { ui.askLocation() }
                PermRow(Icons.Rounded.Person, "কন্ট্যাক্ট (মুখে বলে কল/WhatsApp)") { ui.askContacts() }
                Spacer(Modifier.height(24.dp))
                GradButton("শেষ! মিউকে দেখো", Modifier.fillMaxWidth(), coral = true) {
                    if (app.store.value.habits.isEmpty()) listOf("পানি খাওয়া" to "water", "পড়াশোনা" to "book", "নামাজ" to "prayer").forEach { (n, ic) -> app.store.addHabit(n, ic) }
                    app.store.setSettings { it.copy(onboarded = true) }
                    val c = app.store.value.profile.let { it.callMe.ifBlank { it.name.ifBlank { "বন্ধু" } } }
                    app.miu.setFeel(Feel.LOVE, 4000)
                    app.miu.say("হ্যালো $c! আমি মিউ। আজ থেকে আমরা বন্ধু। যখন খুশি আমাকে ডেকো!")
                }
                Text("আগের ধাপ", color = C.soft, modifier = Modifier.padding(12.dp).clickable { step-- })
            }
        }
    }
}

@Composable
private fun PermRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Glass(Modifier.fillMaxWidth().padding(top = 8.dp), padding = 12.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, C.cyan, 38.dp, 20.dp, 12.dp)
            Spacer(Modifier.width(12.dp))
            Text(text, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("অনুমতি দাও", color = C.cyan, fontSize = 13.sp)
        }
    }
}

