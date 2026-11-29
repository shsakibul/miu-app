package com.shsakib.miu.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.MiuApp
import com.shsakib.miu.data.ChatMsg
import com.shsakib.miu.data.look

@Composable
fun ChatScreen(app: MiuApp, ui: UiActions) {
    val db by app.store.db.collectAsState()
    val feel by app.miu.feel.collectAsState()
    val act by app.miu.act.collectAsState()
    val live by app.miu.live.collectAsState()
    val busy by app.miu.busy.collectAsState()
    val heard by app.ear.partial.collectAsState()
    val level by app.ear.level.collectAsState()
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val chats = db.chats.takeLast(100)

    LaunchedEffect(chats.size, live?.length) {
        val n = chats.size + (if (live != null) 1 else 0)
        if (n > 0) list.scrollToItem(n - 1)
    }

    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val imeVisible = WindowInsets.isImeVisible
    Column(Modifier.fillMaxSize().imePadding().padding(bottom = if (imeVisible) 6.dp else 96.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(C.card2).border(1.dp, C.line, CircleShape)) {
                CatView(feel, act, level, Modifier.fillMaxSize(), body = false, glow = false, look = db.settings.look())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("মিউ", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    when (act) {
                        Act.LISTENING -> if (heard.isBlank()) "শুনছি…" else "“$heard”"
                        Act.THINKING -> "ভাবছি…"; Act.TALKING -> "বলছি…"
                        else -> if (app.miu.hasKey()) "অনলাইন" else "API কী নেই — ‘আমি’ পেজে বসাও"
                    },
                    color = C.cyan, fontSize = 13.sp, maxLines = 1,
                )
            }
            Pill(if (db.settings.autoListen) "আড্ডা চালু" else "আড্ডা মোড", db.settings.autoListen) {
                app.store.setSettings { it.copy(autoListen = !it.autoListen) }
            }
            Box(Modifier.padding(start = 6.dp).size(36.dp).clip(CircleShape).background(C.card2).clickable { ui.openMe() }, contentAlignment = Alignment.Center) {
                Icon(androidx.compose.material.icons.Icons.Rounded.Settings, "সেটিংস", tint = C.text, modifier = Modifier.size(18.dp))
            }
            if (busy) Box(Modifier.padding(start = 6.dp).size(36.dp).clip(CircleShape).background(C.card2).clickable { app.miu.stop() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, "থামো", tint = C.coral, modifier = Modifier.size(18.dp))
            }
        }

        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (chats.isEmpty() && live == null) item {
                Bubble(ChatMsg(0, "miu", "হ্যালো! আমি মিউ, তোমার ছোট্ট বন্ধু। নিচের মাইকে চাপো, অথবা লেখো। যেমন: “কাল সকাল ১০টায় স্কুল, মনে করিয়ে দিও”", 0))
            }
            items(chats, key = { it.id }) { Bubble(it) }
            live?.let { l -> item(key = "live") { Bubble(ChatMsg(-1, "miu", if (l.isEmpty()) "…" else l, 0)) } }
        }

        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(C.card2).border(1.dp, C.line, CircleShape).clickable { ui.pickImage() }, contentAlignment = Alignment.Center) {
                Icon(androidx.compose.material.icons.Icons.Rounded.AddPhotoAlternate, "ছবি পাঠাও", tint = C.cyan)
            }
            Spacer(Modifier.width(8.dp))
            TextField(
                value = input, onValueChange = { input = it },
                placeholder = { Text("মিউকে কিছু লেখো…") },
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).border(1.dp, C.line, RoundedCornerShape(26.dp)),
                maxLines = 4,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = C.card2, unfocusedContainerColor = C.card2,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = C.text, unfocusedTextColor = C.text, cursorColor = C.cyan,
                    focusedPlaceholderColor = C.soft, unfocusedPlaceholderColor = C.soft,
                ),
            )
            if (input.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(52.dp).clip(CircleShape).background(C.grad).clickable { app.miu.send(input); input = "" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Send, "পাঠাও", tint = C.navy)
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: ChatMsg) {
    when (m.role) {
        "act" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val key = m.text.substringBefore("::", "remind")
            val text = m.text.substringAfter("::").replace(Regex("^[^\\p{L}\\p{N}]+"), "")
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x1FB8FF5C)).border(1.dp, Color(0x33B8FF5C), RoundedCornerShape(14.dp)).padding(10.dp, 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(MiuIcons.action(key), null, tint = C.lime, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(text, fontSize = 13.sp, color = C.lime)
            }
        }
        "user" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Text(m.text, color = C.navy, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)).background(C.grad).padding(14.dp, 10.dp))
        }
        else -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(m.text, color = C.text, fontSize = 16.sp,
                modifier = Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp))
                    .background(Brush.verticalGradient(listOf(C.card2, C.card))).border(1.dp, C.line, RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)).padding(14.dp, 10.dp))
        }
    }
}
