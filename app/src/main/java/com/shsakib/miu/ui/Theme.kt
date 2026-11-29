@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.shsakib.miu.ui

import android.content.Context
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shsakib.miu.brain.Feel

object C {
    val bg = Color(0xFF070B1E)
    val bg2 = Color(0xFF0D1330)
    val card = Color(0xFF121933)
    val card2 = Color(0xFF19213F)
    val line = Color(0x1FFFFFFF)
    val cyan = Color(0xFF6FF3FF)
    val blue = Color(0xFF2F86FF)
    val coral = Color(0xFFFF8A73)
    val pink = Color(0xFFFF8FB1)
    val lime = Color(0xFFB8FF5C)
    val text = Color(0xFFF2F5FF)
    val soft = Color(0xFF8E97B8)
    val navy = Color(0xFF0B1030)
    val grad = Brush.linearGradient(listOf(Color(0xFF6FF3FF), Color(0xFF2F86FF)))
    val coralGrad = Brush.linearGradient(listOf(Color(0xFFFFA17A), Color(0xFFFF5E8A)))
    val bgBrush = Brush.verticalGradient(listOf(Color(0xFF0D1433), Color(0xFF070B1E), Color(0xFF060918)))
}

object Fonts {
    @Volatile private var family: FontFamily? = null
    fun get(ctx: Context): FontFamily = family ?: run {
        val f = runCatching {
            val am = ctx.assets
            val path = "fonts/NotoSansBengali.ttf"
            am.open(path).close()
            fun w(weight: Int) = androidx.compose.ui.text.font.Font(
                path, am, FontWeight(weight),
                variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(weight)),
            )
            FontFamily(w(400), w(500), w(600), w(700))
        }.getOrDefault(FontFamily.Default)
        family = f; f
    }
}

@Composable
fun MiuTheme(content: @Composable () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val ff = remember { Fonts.get(ctx) }
    val base = Typography()
    fun TextStyle.f() = copy(fontFamily = ff)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.cyan, onPrimary = C.navy, secondary = C.coral, onSecondary = Color.White,
            background = C.bg, surface = C.card, onBackground = C.text, onSurface = C.text,
            surfaceVariant = C.card2, onSurfaceVariant = C.soft, outline = C.line,
            primaryContainer = Color(0xFF16304F), onPrimaryContainer = C.cyan,
        ),
        typography = Typography(
            displayLarge = base.displayLarge.f(), displayMedium = base.displayMedium.f(), displaySmall = base.displaySmall.f(),
            headlineLarge = base.headlineLarge.f(), headlineMedium = base.headlineMedium.f(), headlineSmall = base.headlineSmall.f(),
            titleLarge = base.titleLarge.f(), titleMedium = base.titleMedium.f(), titleSmall = base.titleSmall.f(),
            bodyLarge = base.bodyLarge.f(), bodyMedium = base.bodyMedium.f(), bodySmall = base.bodySmall.f(),
            labelLarge = base.labelLarge.f(), labelMedium = base.labelMedium.f(), labelSmall = base.labelSmall.f(),
        ),
        content = content,
    )
}

/** Miu, animated. */
@Composable
fun CatView(feel: Feel, act: Act, level: Float, modifier: Modifier = Modifier, body: Boolean = true, glow: Boolean = true, outfit: String = "none") {
    val painter = remember { CatPainter() }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) withFrameNanos { n -> if (start < 0) start = n; t = (n - start) / 1e9f }
    }
    Canvas(modifier) {
        val tt = t
        drawIntoCanvas { painter.draw(it.nativeCanvas, size.width, size.height, feel, act, tt, level, body, glow, outfit) }
    }
}

/** Same cat as a plain Android View (for the floating overlay). */
class CatSurface(ctx: Context) : View(ctx) {
    var feel = Feel.NORMAL
    var act = Act.IDLE
    var level = 0f
    var body = true
    var outfit = "none"
    private val painter = CatPainter()
    private val start = SystemClock.uptimeMillis()
    override fun onDraw(canvas: android.graphics.Canvas) {
        painter.draw(canvas, width.toFloat(), height.toFloat(), feel, act, (SystemClock.uptimeMillis() - start) / 1000f, level, body, true, outfit)
        postInvalidateOnAnimation()
    }
}

@Composable
fun Glass(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    padding: Dp = 16.dp,
    brush: Brush? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    var m = modifier.clip(shape)
    m = if (brush != null) m.background(brush) else m.background(Brush.verticalGradient(listOf(C.card2, C.card)))
    m = m.border(BorderStroke(1.dp, C.line), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun Label(text: String, color: Color = C.cyan) =
    Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) C.grad else Brush.linearGradient(listOf(C.card2, C.card2)))
            .border(1.dp, if (selected) Color.Transparent else C.line, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(text, color = if (selected) C.navy else C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun GradButton(text: String, modifier: Modifier = Modifier, coral: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val fg = if (coral) Color.White else C.navy
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (coral) C.coralGrad else C.grad).clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { androidx.compose.material3.Icon(icon, null, tint = fg, modifier = Modifier.padding(end = 6.dp).size(20.dp)) }
            Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50)).border(1.dp, C.line, RoundedCornerShape(50)).background(C.card2)
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = C.text, fontWeight = FontWeight.Medium, fontSize = 14.sp) }
}

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) Text(action, color = C.cyan, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onAction))
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = C.cyan, unfocusedBorderColor = C.line, focusedContainerColor = C.card2, unfocusedContainerColor = C.card2,
    cursorColor = C.cyan, focusedTextColor = C.text, unfocusedTextColor = C.text, focusedLabelColor = C.cyan, unfocusedLabelColor = C.soft,
    focusedPlaceholderColor = C.soft, unfocusedPlaceholderColor = C.soft,
)

@Composable
fun Ring(progress: Float, modifier: Modifier = Modifier, stroke: Dp = 8.dp, color: Brush = C.grad) {
    Canvas(modifier) {
        val sw = stroke.toPx()
        val st = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val tl = androidx.compose.ui.geometry.Offset(sw / 2, sw / 2)
        val sz = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
        drawArc(Color(0x22FFFFFF), -90f, 360f, false, tl, sz, style = st)
        drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, tl, sz, style = st)
    }
}

