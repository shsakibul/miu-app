package com.shsakib.miu.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.shsakib.miu.MiuApp

class MainActivity : ComponentActivity() {
    private val app by lazy { MiuApp.get(this) }

    private val micPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) app.miu.listen() else toast("কথা শুনতে মাইক্রোফোনের অনুমতি লাগবে")
    }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            toast("মডেল কপি হচ্ছে, একটু অপেক্ষা করো…")
            app.models.import(uri) { ok ->
                if (ok) {
                    app.store.setSettings { it.copy(modelId = "custom") }
                    app.miu.bootBrain(force = true)
                    toast("মডেল যোগ হয়েছে!")
                } else toast("এটা সঠিক মডেল ফাইল মনে হচ্ছে না")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        app.voice // warm up TTS
        app.miu.bootBrain()
        setContent {
            MiuTheme {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                Scaffold(
                    containerColor = C.bg,
                    bottomBar = {
                        NavigationBar(containerColor = C.card) {
                            val items = listOf(
                                "মিউ" to Icons.Filled.Face, "কাজ" to Icons.Filled.List,
                                "আমার কথা" to Icons.Filled.Person, "সেটিংস" to Icons.Filled.Settings,
                            )
                            items.forEachIndexed { i, (label, icon) ->
                                NavigationBarItem(
                                    selected = tab == i, onClick = { tab = i },
                                    icon = { Icon(icon, label) }, label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(indicatorColor = C.coral.copy(alpha = 0.18f)),
                                )
                            }
                        }
                    },
                ) { pad ->
                    Box(Modifier.padding(pad)) {
                        when (tab) {
                            0 -> ChatScreen(app, onMic = ::askMic, onGoSettings = { tab = 3 })
                            1 -> TasksScreen(app)
                            2 -> SkillsScreen(app)
                            else -> SettingsScreen(app, onImport = { picker.launch(arrayOf("*/*")) })
                        }
                    }
                }
            }
        }
    }

    private fun askMic() {
        if (app.ear.listening.value) { app.ear.stop(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) app.miu.listen()
        else micPerm.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
