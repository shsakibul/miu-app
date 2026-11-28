package com.shsakib.miu.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

enum class Mood { SLEEPY, IDLE, LISTENING, THINKING, TALKING, HAPPY }

/** Miu's animated face — the same look the desk gadget's screen will have. */
@Composable
fun CatFace(mood: Mood, level: Float, modifier: Modifier = Modifier) {
    val blink = remember { Animatable(1f) }
    val lookX = remember { Animatable(0f) }
    val lookY = remember { Animatable(0f) }
    val inf = rememberInfiniteTransition(label = "face")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "t")
    val mouth by inf.animateFloat(0.15f, 1f, infiniteRepeatable(tween(170), RepeatMode.Reverse), label = "m")

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2200, 5200))
            blink.animateTo(0.06f, tween(70)); blink.animateTo(1f, tween(120))
            if (Random.nextInt(5) == 0) { delay(140); blink.animateTo(0.06f, tween(70)); blink.animateTo(1f, tween(120)) }
        }
    }
    LaunchedEffect(mood) {
        when (mood) {
            Mood.THINKING -> { launch { lookX.animateTo(0.7f, tween(300)) }; lookY.animateTo(-0.7f, tween(300)) }
            Mood.LISTENING, Mood.TALKING, Mood.HAPPY -> { launch { lookX.animateTo(0f, tween(250)) }; lookY.animateTo(0f, tween(250)) }
            else -> while (true) {
                launch { lookX.animateTo(Random.nextFloat() * 1.4f - 0.7f, tween(450)) }
                lookY.animateTo(Random.nextFloat() * 0.8f - 0.4f, tween(450))
                delay(Random.nextLong(1600, 3600))
                launch { lookX.animateTo(0f, tween(400)) }; lookY.animateTo(0f, tween(400))
                delay(Random.nextLong(1500, 3000))
            }
        }
    }

    Canvas(modifier) {
        val w = size.width; val h = size.height
        val r = h * 0.16f
        drawRoundRect(
            Brush.verticalGradient(listOf(C.navy2, C.navy)),
            cornerRadius = CornerRadius(r, r),
        )
        drawRoundRect(Color.White.copy(alpha = 0.05f), topLeft = Offset(w * 0.04f, h * 0.05f), size = Size(w * 0.92f, h * 0.18f), cornerRadius = CornerRadius(r, r))

        val bob = if (mood == Mood.LISTENING) sin(t * 6.283f) * h * 0.015f else 0f
        val eyeW = w * 0.15f
        val eyeH = h * 0.40f * (if (mood == Mood.LISTENING) 1.08f else 1f)
        val cy = h * 0.43f + lookY.value * h * 0.05f + bob
        val cx1 = w * 0.32f + lookX.value * w * 0.035f
        val cx2 = w * 0.68f + lookX.value * w * 0.035f

        for (cx in listOf(cx1, cx2)) {
            when (mood) {
                Mood.HAPPY, Mood.TALKING -> happyEye(cx, cy, eyeW, eyeH)
                Mood.SLEEPY -> drawLine(C.cyan, Offset(cx - eyeW * 0.5f, cy + eyeH * 0.1f), Offset(cx + eyeW * 0.5f, cy + eyeH * 0.1f), strokeWidth = eyeW * 0.22f, cap = StrokeCap.Round)
                else -> openEye(cx, cy, eyeW, eyeH * blink.value)
            }
            drawOval(C.pink.copy(alpha = 0.33f), topLeft = Offset(cx - eyeW * 0.95f + (if (cx == cx1) -eyeW * 0.25f else eyeW * 0.25f), cy + eyeH * 0.48f), size = Size(eyeW * 1.1f, eyeH * 0.2f))
        }

        // nose
        val nx = w / 2; val ny = h * 0.70f + bob
        val nose = Path().apply { moveTo(nx - w * 0.022f, ny); lineTo(nx + w * 0.022f, ny); lineTo(nx, ny + h * 0.035f); close() }
        drawPath(nose, C.pink)
        // mouth
        val mw = w * 0.045f
        if (mood == Mood.TALKING) {
            val open = h * 0.07f * mouth
            drawOval(C.pink, topLeft = Offset(nx - mw * 0.7f, ny + h * 0.05f), size = Size(mw * 1.4f, open + h * 0.012f))
        } else {
            val my = ny + h * 0.035f
            val st = Stroke(width = w * 0.008f, cap = StrokeCap.Round)
            drawArc(C.cyan.copy(alpha = 0.85f), 0f, 180f, false, topLeft = Offset(nx - mw, my - mw * 0.5f), size = Size(mw, mw), style = st)
            drawArc(C.cyan.copy(alpha = 0.85f), 0f, 180f, false, topLeft = Offset(nx, my - mw * 0.5f), size = Size(mw, mw), style = st)
        }
        // whiskers
        val wc = C.cyan.copy(alpha = 0.25f)
        for (s in listOf(-1f, 1f)) for (k in 0..1) {
            val y0 = ny + h * (0.01f + k * 0.05f)
            drawLine(wc, Offset(nx + s * w * 0.12f, y0), Offset(nx + s * w * 0.27f, y0 - h * 0.03f + k * h * 0.05f), strokeWidth = w * 0.006f, cap = StrokeCap.Round)
        }
        if (mood == Mood.THINKING) {
            for (i in 0..2) {
                val a = ((t * 3 - i) % 3).coerceIn(0f, 1f)
                drawCircle(C.cyan.copy(alpha = 0.3f + 0.7f * a), radius = h * 0.022f, center = Offset(w * (0.82f + i * 0.045f), h * 0.16f))
            }
        }
        if (mood == Mood.LISTENING) {
            for (i in 0..4) {
                val bar = h * (0.04f + 0.12f * level * (0.5f + 0.5f * sin(t * 25f + i)))
                drawRoundRect(C.cyan.copy(alpha = 0.8f), topLeft = Offset(w * 0.84f + i * w * 0.025f, h * 0.88f - bar), size = Size(w * 0.012f, bar), cornerRadius = CornerRadius(4f, 4f))
            }
        }
        if (mood == Mood.SLEEPY) {
            drawCircle(C.cyan.copy(alpha = 0.6f * (1 - t)), radius = h * (0.02f + 0.03f * t), center = Offset(w * 0.82f, h * (0.25f - 0.1f * t)))
        }
    }
}

private fun DrawScope.openEye(cx: Float, cy: Float, ew: Float, eh: Float) {
    val glow = C.cyan.copy(alpha = 0.18f)
    drawRoundRect(glow, topLeft = Offset(cx - ew * 0.72f, cy - eh * 0.5f - ew * 0.2f), size = Size(ew * 1.44f, eh + ew * 0.4f), cornerRadius = CornerRadius(ew * 0.7f, ew * 0.7f))
    drawRoundRect(C.cyan, topLeft = Offset(cx - ew / 2, cy - eh / 2), size = Size(ew, eh), cornerRadius = CornerRadius(ew * 0.5f, ew * 0.5f))
    if (eh > ew * 0.9f) {
        drawCircle(Color.White, radius = ew * 0.17f, center = Offset(cx + ew * 0.13f, cy - eh * 0.25f))
        drawCircle(Color.White.copy(alpha = 0.7f), radius = ew * 0.08f, center = Offset(cx - ew * 0.15f, cy + eh * 0.12f))
    }
}

private fun DrawScope.happyEye(cx: Float, cy: Float, ew: Float, eh: Float) {
    val s = ew * 1.2f
    drawArc(
        C.cyan, 200f, 140f, false,
        topLeft = Offset(cx - s / 2, cy - s * 0.25f), size = Size(s, s),
        style = Stroke(width = ew * 0.32f, cap = StrokeCap.Round),
    )
}
