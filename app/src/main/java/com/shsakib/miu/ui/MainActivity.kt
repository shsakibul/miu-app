package com.shsakib.miu.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.shsakib.miu.MiuApp
import com.shsakib.miu.alarm.Alarms
import com.shsakib.miu.wake.WakeService

class MainActivity : ComponentActivity() {
    private val app by lazy { MiuApp.get(this) }
    private val tab = mutableIntStateOf(0)
    private val showMe = mutableStateOf(false)

    private val micPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { app.miu.listen(); maybeStartWake() } else toast("কথা শুনতে মাইক্রোফোনের অনুমতি লাগবে")
    }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val micOnly = registerForActivityResult(ActivityResultContracts.RequestPermission()) { maybeStartWake() }
    private val locPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) fetchLocation() else toast("এলাকা ছাড়া শহর বেছে নাও") }
    private val exporter = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            contentResolver.openOutputStream(uri)!!.use { it.write(app.store.exportJson().toByteArray()) }
            toast("ব্যাকআপ সেভ হলো")
        }.onFailure { toast("সেভ করা গেল না") }
    }
    private val contactsPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) toast("অনুমতি পেয়েছি, এবার আবার বলো")
    }
    private val imagePicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val b64 = runCatching { encodeImage(uri) }.getOrNull()
            if (b64 == null) toast("ছবিটা খোলা গেল না") else { tab.intValue = 1; showMe.value = false; app.miu.sendImage(b64) }
        }
    }
    private val importer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val ok = runCatching { contentResolver.openInputStream(uri)!!.use { it.bufferedReader().readText() } }.getOrNull()?.let { app.store.importJson(it) } ?: false
            if (ok) { Alarms.rescheduleAll(this); toast("ব্যাকআপ ফিরিয়ে আনা হলো") } else toast("ফাইলটা ঠিক নেই")
        }
    }

    val actions by lazy {
        UiActions(
            askMic = ::askMic,
            askNotif = { if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) },
            askLocation = { locPerm.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
            askOverlay = {
                runCatching { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
            },
            setWake = { on ->
                app.store.setSettings { it.copy(wakeEnabled = on) }
                if (on) {
                    if (!hasMic()) micOnly.launch(Manifest.permission.RECORD_AUDIO) else maybeStartWake()
                } else WakeService.stop(this)
            },
            export = { exporter.launch("miu-backup.json") },
            import = { importer.launch(arrayOf("application/json", "*/*")) },
            openMe = { showMe.value = true },
            goTab = { tab.intValue = it; showMe.value = false },
            pickImage = { imagePicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            askContacts = { contactsPerm.launch(Manifest.permission.READ_CONTACTS) },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 33 && app.store.value.settings.onboarded &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        app.voice // warm up the voice
        handleIntent(intent)
        setContent {
            MiuTheme {
                val db by app.store.db.collectAsState()
                if (!db.settings.onboarded) Onboarding(app, actions)
                else Shell()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        maybeStartWake()
        runCatching { Alarms.ensurePrayer(this) }
        MiuWidget.refresh(this)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action == ACTION_LISTEN || i?.action == Intent.ACTION_ASSIST || i?.action == "android.intent.action.VOICE_COMMAND") {
            tab.intValue = 1; showMe.value = false
            window.decorView.postDelayed({ askMic() }, 350)
        }
    }

    @Composable
    private fun Shell() {
        var t by tab
        var me by showMe
        BackHandler(enabled = me || t != 0) { if (me) me = false else t = 0 }
        val need by app.miu.needPermission.collectAsState()
        androidx.compose.runtime.LaunchedEffect(need) {
            if (need == Manifest.permission.READ_CONTACTS) { app.miu.needPermission.value = null; contactsPerm.launch(Manifest.permission.READ_CONTACTS) }
        }
        Box(Modifier.fillMaxSize().background(C.bgBrush)) {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                if (me) MeScreen(app, actions, onBack = { me = false })
                else when (t) {
                    0 -> HomeScreen(app, actions)
                    1 -> ChatScreen(app, actions)
                    2 -> TasksScreen(app)
                    else -> HabitsScreen(app)
                }
            }
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            val imeVisible = WindowInsets.isImeVisible
            if (!me && !imeVisible) BottomBar(t, onTab = { t = it }, onMic = ::askMic, Modifier.align(Alignment.BottomCenter))
        }
    }

    @Composable
    private fun BottomBar(sel: Int, onTab: (Int) -> Unit, onMic: () -> Unit, modifier: Modifier) {
        val listening by app.ear.listening.collectAsState()
        Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.BottomCenter) {
            Row(
                Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(34.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xF21A2242), Color(0xF20F1430))))
                    .border(1.dp, C.line, RoundedCornerShape(34.dp)).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavItem("হোম", Icons.Filled.Home, sel == 0, Modifier.weight(1f)) { onTab(0) }
                NavItem("কথা", Icons.Filled.Face, sel == 1, Modifier.weight(1f)) { onTab(1) }
                Spacer(Modifier.width(76.dp))
                NavItem("কাজ", Icons.Filled.List, sel == 2, Modifier.weight(1f)) { onTab(2) }
                NavItem("অভ্যাস", Icons.Filled.Star, sel == 3, Modifier.weight(1f)) { onTab(3) }
            }
            Box(
                Modifier.offset(y = (-22).dp).size(72.dp).clip(CircleShape)
                    .background(if (listening) C.coralGrad else C.grad)
                    .border(4.dp, C.bg, CircleShape)
                    .clickable(onClick = onMic),
                contentAlignment = Alignment.Center,
            ) { MicGlyph(Modifier.size(30.dp), if (listening) Color.White else C.navy) }
        }
    }

    @Composable
    private fun NavItem(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
        Column(
            modifier.clip(RoundedCornerShape(20.dp)).clickable(interactionSource = remember2(), indication = null, onClick = onClick).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, label, tint = if (selected) C.cyan else C.soft, modifier = Modifier.size(22.dp))
            Text(label, color = if (selected) C.cyan else C.soft, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        }
    }

    @Composable private fun remember2() = androidx.compose.runtime.remember { MutableInteractionSource() }

    fun askMic() {
        if (app.ear.listening.value) { app.ear.stop(); return }
        if (hasMic()) app.miu.listen() else micPerm.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun maybeStartWake() {
        if (app.store.value.settings.wakeEnabled && hasMic()) WakeService.start(this)
    }

    @SuppressLint("MissingPermission")
    private fun fetchLocation() {
        val lm = getSystemService(LocationManager::class.java)
        fun save(l: Location) {
            app.store.setSettings { it.copy(lat = l.latitude, lon = l.longitude, city = "আমার এলাকা") }
            app.store.value.reminders.filter { it.kind == "prayer" }.forEach { Alarms.remove(this, it.id) }
            Alarms.ensurePrayer(this)
            toast("এলাকা ঠিক করা হলো")
        }
        val best = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
        if (best != null) { save(best); return }
        runCatching {
            if (Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, mainExecutor) { l -> if (l != null) save(l) else toast("এলাকা পাওয়া যায়নি, শহর বেছে নাও") }
            else lm.requestSingleUpdate(LocationManager.NETWORK_PROVIDER, { l -> save(l) }, mainLooper)
        }.onFailure { toast("এলাকা পাওয়া যায়নি, শহর বেছে নাও") }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    /** Shrinks a photo to ~1280px JPEG and returns it as base64 for Gemini. */
    private fun encodeImage(uri: Uri): String {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
        val bmp = contentResolver.openInputStream(uri)!!.use {
            android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
        }!!
        val scale = 1280f / maxOf(bmp.width, bmp.height)
        val out = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val bos = java.io.ByteArrayOutputStream()
        out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, bos)
        return android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP)
    }

    companion object { const val ACTION_LISTEN = "com.shsakib.miu.LISTEN" }
}

class UiActions(
    val askMic: () -> Unit,
    val askNotif: () -> Unit,
    val askLocation: () -> Unit,
    val askOverlay: () -> Unit,
    val setWake: (Boolean) -> Unit,
    val export: () -> Unit,
    val import: () -> Unit,
    val openMe: () -> Unit,
    val goTab: (Int) -> Unit,
    val pickImage: () -> Unit = {},
    val askContacts: () -> Unit = {},
)

@Composable
fun MicGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRoundRect(color, topLeft = Offset(w * 0.33f, 0f), size = Size(w * 0.34f, h * 0.62f), cornerRadius = CornerRadius(w * 0.17f, w * 0.17f))
        drawArc(color, 0f, 180f, false, topLeft = Offset(w * 0.18f, h * 0.22f), size = Size(w * 0.64f, h * 0.55f), style = Stroke(w * 0.09f, cap = StrokeCap.Round))
        drawLine(color, Offset(w / 2, h * 0.78f), Offset(w / 2, h * 0.95f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}
