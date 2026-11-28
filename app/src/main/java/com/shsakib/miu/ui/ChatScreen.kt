package com.shsakib.miu.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.MiuApp
import com.shsakib.miu.brain.BrainState
import com.shsakib.miu.data.ChatMsg

@Composable
fun ChatScreen(app: MiuApp, onMic: () -> Unit, onGoSettings: () -> Unit) {
    val db by app.store.db.collectAsState()
    val mood by app.miu.mood.collectAsState()
    val live by app.miu.live.collectAsState()
    val busy by app.miu.busy.collectAsState()
    val brain by app.brain.state.collectAsState()
    val listening by app.ear.listening.collectAsState()
    val heard by app.ear.partial.collectAsState()
    val level by app.ear.level.collectAsState()
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val chats = db.chats.takeLast(80)

    LaunchedEffect(chats.size, live?.length) {
        val n = chats.size + (if (live != null) 1 else 0)
        if (n > 0) list.scrollToItem(n - 1)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp)) {
            CatFace(mood, level, Modifier.fillMaxWidth().aspectRatio(2.1f))
        }
        val status = when {
            listening -> if (heard.isBlank()) "শুনছি…" else "“$heard”"
            busy && live.isNullOrEmpty() -> "ভাবছি…"
            brain is BrainState.Loading -> "মিউ ঘুম থেকে উঠছে… (প্রথমবার একটু সময় লাগে)"
            brain is BrainState.NoModel -> "AI মডেল নামানো হয়নি — এখানে চাপো"
            brain is BrainState.Error -> "মডেল চালু হয়নি — সেটিংস দেখো"
            else -> "তোমার মিউ " + (if ((brain as? BrainState.Ready)?.gpu == true) "• GPU" else "• CPU")
        }
        Text(
            status, color = C.soft, fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .clickable(enabled = brain is BrainState.NoModel || brain is BrainState.Error) { onGoSettings() },
        )

        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (chats.isEmpty() && live == null) item {
                Bubble(ChatMsg(0, "miu", "হ্যালো! আমি মিউ 🐱 তোমার ছোট্ট বন্ধু। কথা বলতে নিচের মাইকে চাপো। যেমন বলো: “কাল সকাল ১০টায় স্কুল, মনে করিয়ে দিও”", 0))
            }
            items(chats, key = { it.id }) { Bubble(it) }
            live?.let { l -> item(key = "live") { Bubble(ChatMsg(-1, "miu", if (l.isEmpty()) "…" else l, 0)) } }
        }

        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = db.settings.autoListen,
                onClick = { app.store.setSettings { it.copy(autoListen = !it.autoListen) } },
                label = { Text(if (db.settings.autoListen) "আড্ডা মোড চালু" else "আড্ডা মোড") },
            )
            Spacer(Modifier.weight(1f))
            if (busy) IconButton(onClick = { app.miu.stop() }) { Icon(Icons.Filled.Close, "থামো", tint = C.coralDark) }
        }

        Row(Modifier.padding(12.dp, 4.dp, 12.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = input, onValueChange = { input = it },
                placeholder = { Text("মিউকে কিছু লেখো…") },
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(26.dp)),
                maxLines = 4,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = C.card, unfocusedContainerColor = C.card,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            Spacer(Modifier.width(10.dp))
            if (input.isNotBlank()) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(C.coral).clickable { app.miu.send(input); input = "" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Send, "পাঠাও", tint = Color.White) }
            } else {
                MicButton(listening, onMic)
            }
        }
    }
}

@Composable
private fun Bubble(m: ChatMsg) {
    when (m.role) {
        "act" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(m.text, fontSize = 13.sp, color = Color(0xFF1E6B4F), modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(C.mint).padding(12.dp, 6.dp))
        }
        "user" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Text(
                m.text, color = Color.White, fontSize = 16.sp,
                modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)).background(C.coral).padding(14.dp, 10.dp),
            )
        }
        else -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                m.text, color = C.ink, fontSize = 16.sp,
                modifier = Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)).background(C.card).padding(14.dp, 10.dp),
            )
        }
    }
}

@Composable
private fun MicButton(active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(60.dp).clip(CircleShape).background(if (active) C.coralDark else C.navy).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val w = size.width; val h = size.height
            val col = if (active) Color.White else C.cyan
            drawRoundRect(col, topLeft = Offset(w * 0.33f, 0f), size = Size(w * 0.34f, h * 0.62f), cornerRadius = CornerRadius(w * 0.17f, w * 0.17f))
            drawArc(col, 0f, 180f, false, topLeft = Offset(w * 0.18f, h * 0.22f), size = Size(w * 0.64f, h * 0.55f), style = Stroke(w * 0.08f, cap = StrokeCap.Round))
            drawLine(col, Offset(w / 2, h * 0.78f), Offset(w / 2, h * 0.95f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        }
    }
}
