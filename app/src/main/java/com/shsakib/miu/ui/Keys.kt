package com.shsakib.miu.ui

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.shsakib.miu.MiuApp
import com.shsakib.miu.brain.Provider
import com.shsakib.miu.brain.Providers
import com.shsakib.miu.data.keyMap
import com.shsakib.miu.data.withKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Reads a copied API key when the user comes back to Miu, so they never have to paste. */
@Composable
fun OnResumeClipboard(onKey: (Provider, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = ctx as? ComponentActivity ?: return
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) scope.launch {
                delay(600)
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull().orEmpty().trim()
                Providers.detect(text)?.let { onKey(it, text) }
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}

/** One service: open its key page, the key fills in by itself, test it. */
@Composable
fun ProviderKeyCard(app: MiuApp, p: Provider, index: Int, showSteps: Boolean = false) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val saved = app.store.value.settings.keyMap()[p.id].orEmpty()
    var key by remember(p.id) { mutableStateOf(saved) }
    var result by remember(p.id) { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testing by remember(p.id) { mutableStateOf(false) }

    fun saveAndTest(k: String) {
        key = k
        app.store.setSettings { it.withKey(p.id, k.trim()) }
        if (k.isBlank()) { result = null; return }
        testing = true; result = null
        scope.launch { result = app.miu.testKey(p.id, k.trim()); testing = false }
    }

    OnResumeClipboard { prov, text ->
        if (prov.id == p.id && text != key) {
            saveAndTest(text)
            Toast.makeText(ctx, "${p.name}-এর কী পাওয়া গেছে, বসিয়ে দিলাম", Toast.LENGTH_SHORT).show()
        }
    }

    Glass(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.Key, if (key.isNotBlank()) C.lime else C.cyan, 40.dp, 20.dp, 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("মস্তিষ্ক ${com.shsakib.miu.brain.Bn.bn(index + 1)}", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(p.name + if (key.isNotBlank()) " · যুক্ত" else " · এখনো নেই", color = C.soft, fontSize = 12.sp)
            }
            result?.let { (ok, _) -> Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, tint = if (ok) C.lime else C.coral) }
        }
        if (showSteps) Text(p.steps, color = C.soft, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GradButton("কী আনতে যাও", Modifier.weight(1f)) { runCatching { uri.openUri(p.keysUrl) } }
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = C.soft, modifier = Modifier.size(18.dp))
        }
        OutlinedTextField(
            key, { v ->
                key = v.trim()
                app.store.setSettings { it.withKey(p.id, key) }
                if (Providers.detect(key)?.id == p.id) saveAndTest(key)
            }, label = { Text("কী (কপি করলেই নিজে বসে যাবে)") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp), colors = fieldColors(),
        )
        when {
            testing -> Text("পরীক্ষা হচ্ছে…", color = C.soft, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            result != null -> Text(result!!.second, color = if (result!!.first) C.lime else C.coral, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (key.isNotBlank()) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("পরীক্ষা করো", color = C.cyan, fontSize = 13.sp, modifier = Modifier.clickable { saveAndTest(key) })
            Text("মুছে ফেলো", color = C.soft, fontSize = 13.sp, modifier = Modifier.clickable { saveAndTest("") })
        }
    }
}
