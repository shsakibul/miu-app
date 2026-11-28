package com.shsakib.miu.ui

import android.Manifest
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.MiuApp
import com.shsakib.miu.R
import com.shsakib.miu.brain.Feel

@Composable
fun Onboarding(app: MiuApp, ui: UiActions) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var call by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().background(C.bgBrush).statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.Center) {
            repeat(4) { i -> Box(Modifier.padding(3.dp).size(if (i == step) 22.dp else 8.dp, 8.dp).clip(CircleShape).background(if (i <= step) C.cyan else C.card2)) }
        }
        when (step) {
            0 -> {
                Spacer(Modifier.height(20.dp))
                CatView(Feel.HAPPY, Act.IDLE, 0f, Modifier.fillMaxWidth().height(300.dp))
                Text("হ্যালো! আমি মিউ", color = C.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("তোমার ছোট্ট বাংলা AI বন্ধু। গল্প করি, মনে করিয়ে দিই, পড়ায় সাহায্য করি।", color = C.soft, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(30.dp))
                GradButton("চলো শুরু করি", Modifier.fillMaxWidth()) { step = 1 }
            }
            1 -> {
                Image(painterResource(R.drawable.miu_logo), null, Modifier.size(110.dp).padding(top = 16.dp))
                Text("তোমাকে কী বলে ডাকব?", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                OutlinedTextField(name, { name = it }, label = { Text("তোমার নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 16.dp), shape = RoundedCornerShape(16.dp), colors = fieldColors())
                OutlinedTextField(call, { call = it }, label = { Text("ডাকনাম (ঐচ্ছিক)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp), colors = fieldColors())
                Spacer(Modifier.height(24.dp))
                GradButton("পরের ধাপ", Modifier.fillMaxWidth()) {
                    app.store.setProfile(app.store.value.profile.copy(name = name.trim(), callMe = call.trim()))
                    step = 2
                }
            }
            2 -> {
                Text("মিউ-এর মাথা চালু করো", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                Text(
                    "১. ফোনের ব্রাউজারে aistudio.google.com/apikey খোলো\n২. Gmail দিয়ে ঢোকো → “Create API key”\n৩. কী কপি করে নিচে বসাও → “সেভ ও পরীক্ষা”\n(চাইলে console.groq.com থেকে ব্যাকআপ কী-ও দাও)",
                    color = C.soft, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp),
                )
                ApiKeyCard(app, compact = true)
                Spacer(Modifier.height(18.dp))
                GradButton("পরের ধাপ", Modifier.fillMaxWidth()) { step = 3 }
                Text("পরে দেব", color = C.soft, modifier = Modifier.padding(12.dp).clickable { step = 3 })
            }
            else -> {
                Text("কয়েকটা অনুমতি", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                Text("মিউ যেন শুনতে পারে, ঠিক সময়ে ডাকতে পারে, আর তোমার এলাকার নামাজ-আবহাওয়া জানে।", color = C.soft, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
                if (Build.VERSION.SDK_INT >= 33) GhostButton("নোটিফিকেশন", Modifier.fillMaxWidth().padding(top = 8.dp)) { ui.askNotif() }
                GhostButton("মাইক্রোফোন", Modifier.fillMaxWidth().padding(top = 8.dp)) { ui.askMic() }
                GhostButton("এলাকা (নামাজ ও আবহাওয়া)", Modifier.fillMaxWidth().padding(top = 8.dp)) { ui.askLocation() }
                Spacer(Modifier.height(24.dp))
                GradButton("শেষ! মিউকে দেখো", Modifier.fillMaxWidth(), coral = true) {
                    if (app.store.value.habits.isEmpty()) listOf("পানি খাওয়া" to "water", "পড়াশোনা" to "book", "নামাজ" to "prayer").forEach { (n, i) -> app.store.addHabit(n, i) }
                    app.store.setSettings { it.copy(onboarded = true) }
                    val c = app.store.value.profile.let { it.callMe.ifBlank { it.name.ifBlank { "বন্ধু" } } }
                    app.miu.setFeel(Feel.LOVE, 4000)
                    app.miu.say("হ্যালো $c! আমি মিউ। আজ থেকে আমরা বন্ধু। যখন খুশি আমাকে ডেকো!")
                }
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}

