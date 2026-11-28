package com.shsakib.miu.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.shsakib.miu.brain.Feel
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class Act { IDLE, LISTENING, THINKING, TALKING }

/**
 * Draws Miu (the logo cat, with a little sitting body) on any Android Canvas.
 * Everything is drawn in a 100×100 virtual box and animated from the time [t] (seconds),
 * so the app screen, the floating overlay and the alarm screen all look exactly the same.
 */
class CatPainter {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cyan = 0xFF5BF7FF.toInt()
    private val blue = 0xFF1E7BFF.toInt()
    private val navy = 0xFF0B1030.toInt()
    private val pink = 0xFFFF8FB1.toInt()
    private val coral = 0xFFFF6B6B.toInt()
    private val headShader = LinearGradient(0f, 8f, 0f, 63f, cyan, blue, Shader.TileMode.CLAMP)
    private val bodyShader = LinearGradient(0f, 54f, 0f, 94f, 0xFF3FD8FF.toInt(), 0xFF1866E6.toInt(), Shader.TileMode.CLAMP)
    private val glowShader = RadialGradient(50f, 50f, 50f, intArrayOf(0x406FF3FF, 0x186FF3FF, 0x006FF3FF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    private val path = Path()
    private val tmp = Path()
    private val m = Matrix()
    private val r = RectF()

    fun draw(c: Canvas, w: Float, h: Float, feel: Feel, act: Act, t: Float, level: Float, body: Boolean = true, glow: Boolean = true) {
        val boxH = if (body) 100f else 68f
        val s = min(w / 100f, h / boxH)
        c.save()
        c.translate((w - 100f * s) / 2f, (h - boxH * s) / 2f)
        c.scale(s, s)

        if (glow) {
            c.save(); c.translate(0f, if (body) 0f else -14f)
            p.reset(); p.isAntiAlias = true; p.shader = glowShader
            c.drawCircle(50f, 50f, 50f, p)
            c.restore()
        }
        p.reset(); p.isAntiAlias = true

        val breathe = sin(t * 2.2f)
        if (body) {
            // shadow
            p.color = 0x55000000; r.set(24f, 91.5f, 76f, 97f); c.drawOval(r, p)
            drawTail(c, feel, t)
            // body
            c.save()
            c.scale(1f, 1f + 0.012f * breathe, 50f, 92f)
            path.reset()
            path.moveTo(34f, 56f)
            path.cubicTo(24f, 64f, 21f, 86f, 30f, 92f)
            path.lineTo(70f, 92f)
            path.cubicTo(79f, 86f, 76f, 64f, 66f, 56f)
            path.close()
            p.shader = bodyShader; c.drawPath(path, p); p.shader = null
            p.color = 0x33FFFFFF; r.set(40f, 68f, 60f, 89f); c.drawOval(r, p)
            // paws
            p.color = 0xFF7FF4FF.toInt()
            r.set(34f, 87f, 47.5f, 95f); c.drawOval(r, p)
            r.set(52.5f, 87f, 66f, 95f); c.drawOval(r, p)
            p.color = 0x55164AB0; p.style = Paint.Style.STROKE; p.strokeWidth = 0.7f; p.strokeCap = Paint.Cap.ROUND
            for (x in listOf(39f, 42.5f, 57.5f, 61f)) c.drawLine(x, 92.5f, x, 94.3f, p)
            p.style = Paint.Style.FILL
            c.restore()
        }

        // ---- head ----
        c.save()
        if (!body) c.translate(0f, -14f)
        val talking = act == Act.TALKING
        val amp = if (talking) 0.35f + 0.65f * abs(sin(t * 13f) * sin(t * 5.3f)) else 0f
        val bob = breathe * 0.6f + (if (talking) amp * 1.1f + sin(t * 3.1f) * 0.6f else 0f)
        val tilt = when (act) {
            Act.LISTENING -> 6f + sin(t * 1.4f) * 1.5f
            Act.THINKING -> -5f
            Act.TALKING -> sin(t * 2.4f) * 5f + sin(t * 6.1f) * 1.2f
            else -> if (feel == Feel.SAD) -3f else sin(t * 0.6f) * 1.5f
        }
        c.translate(0f, bob)
        c.rotate(tilt, 50f, 46f)

        drawEars(c, feel, act, t, level)
        path.reset()
        path.moveTo(34f, 26f); path.lineTo(66f, 26f)
        path.cubicTo(76f, 26f, 80f, 32f, 81f, 40f)
        path.cubicTo(86f, 51f, 82f, 62f, 66f, 62f)
        path.lineTo(34f, 62f)
        path.cubicTo(18f, 62f, 14f, 51f, 19f, 40f)
        path.cubicTo(20f, 32f, 24f, 26f, 34f, 26f)
        path.close()
        p.shader = headShader; c.drawPath(path, p); p.shader = null

        drawWhiskers(c, t)
        drawEyes(c, feel, act, t)
        // blush
        val shy = feel == Feel.SHY || feel == Feel.LOVE
        p.color = if (shy) 0xDDFF8FB1.toInt() else 0x99FF8FB1.toInt()
        val bw = if (shy) 5.6f else 4.6f
        r.set(29.5f - bw, 55f, 29.5f + bw, 59.4f); c.drawOval(r, p)
        r.set(70.5f - bw, 55f, 70.5f + bw, 59.4f); c.drawOval(r, p)
        drawMouth(c, feel, talking, amp)
        c.restore()

        drawExtras(c, feel, act, t, level, body)
        c.restore()
    }

    private fun drawTail(c: Canvas, feel: Feel, t: Float) {
        val (amp, speed) = when (feel) {
            Feel.HAPPY, Feel.LOVE -> 16f to 5f
            Feel.ANGRY -> 24f to 8f
            Feel.SAD, Feel.SLEEPY -> 4f to 1f
            Feel.SURPRISED -> 8f to 9f
            else -> 10f to 1.8f
        }
        c.save()
        c.translate(69f, 87f)
        c.rotate(sin(t * speed) * amp)
        path.reset()
        path.moveTo(0f, 0f)
        path.cubicTo(13f, -2f, 19f, -12f, 16f, -24f)
        path.cubicTo(15f, -28f, 19f, -31f, 21f, -28f)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6.5f; p.strokeCap = Paint.Cap.ROUND
        p.shader = bodyShader
        c.drawPath(path, p)
        p.shader = null; p.style = Paint.Style.FILL
        c.restore()
    }

    private fun earPath(left: Boolean, out: Path) {
        out.reset()
        if (left) {
            out.moveTo(21f, 36f); out.lineTo(24.5f, 9.5f)
            out.quadTo(25.5f, 7f, 27.5f, 8.5f)
            out.lineTo(44f, 28f); out.close()
            // the little notch, like the logo
            tmp.reset(); tmp.moveTo(21f, 15.5f); tmp.lineTo(26.6f, 17.3f); tmp.lineTo(21f, 19.3f); tmp.close()
            out.op(tmp, Path.Op.DIFFERENCE)
            tmp.reset(); tmp.moveTo(21f, 19.8f); tmp.lineTo(26f, 21.3f); tmp.lineTo(21f, 22.9f); tmp.close()
            out.op(tmp, Path.Op.DIFFERENCE)
        } else {
            out.moveTo(56f, 28f); out.lineTo(75.5f, 12.5f)
            out.quadTo(78.5f, 10.5f, 79.5f, 13.5f)
            out.lineTo(80.5f, 38f); out.close()
        }
    }

    private fun drawEars(c: Canvas, feel: Feel, act: Act, t: Float, level: Float) {
        val (rot, lift) = when {
            feel == Feel.ANGRY -> 24f to 2f
            feel == Feel.SAD || feel == Feel.SLEEPY -> 16f to 1.5f
            act == Act.LISTENING -> (-4f - level * 4f) to -1.5f
            feel == Feel.SURPRISED -> -5f to -2f
            else -> 0f to 0f
        }
        val twitch = if (((t * 10).toInt() % 53) < 2) 3f else if (act == Act.TALKING) sin(t * 4.2f) * 4f else 0f
        p.shader = headShader
        earPath(true, path)
        m.reset(); m.setRotate(-rot - twitch, 30f, 32f); m.postTranslate(0f, lift); path.transform(m)
        c.drawPath(path, p)
        earPath(false, path)
        m.reset(); m.setRotate(rot, 70f, 32f); m.postTranslate(0f, lift); path.transform(m)
        c.drawPath(path, p)
        p.shader = null
    }

    private fun drawWhiskers(c: Canvas, t: Float) {
        p.color = 0xFF7DF9FF.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 2.1f; p.strokeCap = Paint.Cap.ROUND
        val tw = sin(t * 3f) * 0.35f
        c.drawLine(8f, 47f + tw, 15.5f, 45.3f, p); c.drawLine(9f, 55f - tw, 16f, 51.6f, p)
        c.drawLine(92f, 47f + tw, 84.5f, 45.3f, p); c.drawLine(91f, 55f - tw, 84f, 51.6f, p)
        p.style = Paint.Style.FILL
    }

    private fun blink(t: Float): Float {
        val ph = t % 3.7f
        val ph2 = (t + 1.3f) % 11.1f
        fun shape(x: Float) = if (x < 0.18f) maxOf(0.06f, abs(cos(x / 0.18f * Math.PI.toFloat()))) else 1f
        return min(shape(ph), shape(ph2))
    }

    private fun drawEyes(c: Canvas, feel: Feel, act: Act, t: Float) {
        val cxs = floatArrayOf(35.5f, 64.5f)
        val cy = 43.8f
        // where Miu looks
        var lx = (sin(t * 0.5f) + 0.3f * sin(t * 1.7f)).coerceIn(-1f, 1f) * 0.8f
        var ly = 0.45f * sin(t * 0.37f)
        when {
            act == Act.THINKING -> { lx = 0.6f; ly = -0.85f }
            act == Act.LISTENING -> { lx *= 0.25f; ly *= 0.2f }
            act == Act.TALKING -> { lx = sin(t * 1.9f) * 0.75f + sin(t * 5.3f) * 0.15f; ly = sin(t * 1.3f) * 0.3f }
            feel == Feel.SAD -> { ly = 0.7f; lx *= 0.3f }
            feel == Feel.SHY -> { lx = -0.7f; ly = 0.6f }
        }
        val closedHappy = feel == Feel.HAPPY && (act != Act.LISTENING)
        for ((i, cx) in cxs.withIndex()) {
            val left = i == 0
            when {
                feel == Feel.SLEEPY -> {
                    p.color = 0xFFFFFFFF.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 2.6f; p.strokeCap = Paint.Cap.ROUND
                    r.set(cx - 7f, cy - 6f, cx + 7f, cy + 4f); c.drawArc(r, 20f, 140f, false, p)
                    p.style = Paint.Style.FILL
                }
                closedHappy -> {
                    p.color = 0xFFFFFFFF.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 3.4f; p.strokeCap = Paint.Cap.ROUND
                    r.set(cx - 8f, cy - 5f, cx + 8f, cy + 9f); c.drawArc(r, 200f, 140f, false, p)
                    p.style = Paint.Style.FILL
                }
                else -> {
                    val rad = when (feel) { Feel.SURPRISED -> 12.6f; else -> if (act == Act.LISTENING) 12.0f else 11.6f }
                    val o = blink(t)
                    r.set(cx - rad, cy - rad * o, cx + rad, cy + rad * o)
                    p.color = 0xFFFFFFFF.toInt(); c.drawOval(r, p)
                    c.save()
                    tmp.reset(); tmp.addOval(r, Path.Direction.CW); c.clipPath(tmp)
                    val px = cx + lx * 3.4f
                    val py = cy + ly * 3f
                    if (feel == Feel.LOVE) {
                        heart(c, px, py + 0.5f, 5.2f, pink)
                    } else {
                        val (prx, pry) = when (feel) { Feel.SURPRISED -> 3.1f to 3.6f; Feel.ANGRY -> 4f to 5f; else -> 5.1f to 6.5f }
                        p.color = navy; r.set(px - prx, py - pry, px + prx, py + pry); c.drawOval(r, p)
                        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(px - 1.5f, py - 2.6f, 1.7f, p)
                        p.color = 0xBBFFFFFF.toInt(); c.drawCircle(px + 1.6f, py + 2.3f, 0.8f, p)
                    }
                    // eyelids for moods (drawn in head colour so they blend in)
                    if (feel == Feel.SAD || feel == Feel.ANGRY) {
                        tmp.reset()
                        val outerHigh = if (feel == Feel.SAD) !left else left // which side stays open
                        val yA = cy - rad - 2f
                        val lowL = if (outerHigh) cy - rad + 2.5f else cy - 1.5f
                        val lowR = if (outerHigh) cy - 1.5f else cy - rad + 2.5f
                        tmp.moveTo(cx - rad - 1f, yA); tmp.lineTo(cx + rad + 1f, yA)
                        tmp.lineTo(cx + rad + 1f, lowR); tmp.lineTo(cx - rad - 1f, lowL); tmp.close()
                        p.shader = headShader; c.drawPath(tmp, p); p.shader = null
                        if (feel == Feel.ANGRY) {
                            p.color = navy; p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f; p.strokeCap = Paint.Cap.ROUND
                            c.drawLine(cx - rad, lowL, cx + rad, lowR, p); p.style = Paint.Style.FILL
                        }
                    }
                    c.restore()
                }
            }
        }
    }

    private fun drawMouth(c: Canvas, feel: Feel, talking: Boolean, amp: Float) {
        c.save(); c.translate(0f, 1.2f)
        // nose
        tmp.reset(); tmp.moveTo(48.4f, 51.6f); tmp.lineTo(51.6f, 51.6f); tmp.lineTo(50f, 53.6f); tmp.close()
        p.color = pink; c.drawPath(tmp, p)
        p.color = navy
        when {
            talking -> {
                r.set(47.4f, 54.3f, 52.6f, 55f + 4.2f * amp); c.drawOval(r, p)
                p.color = pink; r.set(48.3f, 55f + 2.4f * amp, 51.7f, 55.2f + 4f * amp); c.drawOval(r, p)
            }
            feel == Feel.HAPPY || feel == Feel.LOVE -> {
                tmp.reset(); tmp.moveTo(46.6f, 54.4f); tmp.quadTo(50f, 60.5f, 53.4f, 54.4f); tmp.close(); c.drawPath(tmp, p)
                p.color = pink; r.set(48.4f, 56.2f, 51.6f, 58.4f); c.drawOval(r, p)
            }
            feel == Feel.SURPRISED -> c.drawCircle(50f, 56.2f, 1.7f, p)
            feel == Feel.SAD || feel == Feel.ANGRY -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 1.1f; p.strokeCap = Paint.Cap.ROUND
                r.set(47f, 55.2f, 53f, 59.5f); c.drawArc(r, 200f, 140f, false, p); p.style = Paint.Style.FILL
            }
            else -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 1.0f; p.strokeCap = Paint.Cap.ROUND
                r.set(46.8f, 52.2f, 50f, 55.4f); c.drawArc(r, 0f, 180f, false, p)
                r.set(50f, 52.2f, 53.2f, 55.4f); c.drawArc(r, 0f, 180f, false, p)
                p.style = Paint.Style.FILL
            }
        }
        c.restore()
    }

    private fun drawExtras(c: Canvas, feel: Feel, act: Act, t: Float, level: Float, body: Boolean) {
        val dy = if (body) 0f else -14f
        when {
            act == Act.THINKING -> for (i in 0..2) {
                val a = (((t * 2.2f) - i) % 3f).let { if (it < 0) it + 3 else it }.let { if (it < 1f) it else 0.25f }
                p.color = (((90 + 165 * a).toInt().coerceIn(0, 255)) shl 24) or 0x6FF3FF
                c.drawCircle(80f + i * 5.5f, 16f - i * 3.5f + dy, 1.6f + i * 0.4f, p)
            }
            act == Act.LISTENING -> {
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 1.6f
                for (i in 0..2) {
                    val a = ((0.35f + level) * (1f - i * 0.25f)).coerceIn(0.15f, 1f)
                    p.color = ((a * 255).toInt() shl 24) or 0x6FF3FF
                    val rr = 4f + i * 3.4f + sin(t * 6f) * 0.4f
                    r.set(86f - rr, 22f - rr + dy, 86f + rr, 22f + rr + dy); c.drawArc(r, -50f, 100f, false, p)
                }
                p.style = Paint.Style.FILL
            }
        }
        when (feel) {
            Feel.SLEEPY -> {
                p.color = 0xCCFFFFFF.toInt(); p.textSize = 6f; p.isFakeBoldText = true
                val k = (t * 0.6f) % 1f
                c.drawText("z", 78f + k * 4f, 22f - k * 8f + dy, p)
                p.textSize = 4.5f; c.drawText("z", 84f + k * 3f, 14f - k * 6f + dy, p)
                p.isFakeBoldText = false
            }
            Feel.LOVE -> for (i in 0..1) {
                val k = ((t * 0.5f) + i * 0.5f) % 1f
                heart(c, 80f + i * 6f + sin(t * 2f + i) * 1.5f, 24f - k * 16f + dy, 3f + i, ((1 - k) * 230).toInt() shl 24 or 0xFF8FB1)
            }
            Feel.SAD -> {
                val k = (t * 0.35f) % 1f
                p.color = (((1 - k) * 200).toInt() shl 24) or 0x9FE2FF
                c.drawCircle(27.5f, 54f + k * 8f, 1.3f, p)
            }
            Feel.ANGRY -> {
                p.color = coral; p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.strokeCap = Paint.Cap.ROUND
                val cx = 79f; val cy = 22f + dy; val q = 1f + 0.1f * sin(t * 10f)
                for (k in 0..3) {
                    c.save(); c.rotate(45f + 90f * k, cx, cy)
                    r.set(cx + 1.2f * q, cy - 1.6f * q, cx + 4.4f * q, cy + 1.6f * q); c.drawArc(r, 90f, 180f, false, p)
                    c.restore()
                }
                p.style = Paint.Style.FILL
            }
            Feel.SURPRISED -> {
                p.color = 0xFFFFE066.toInt(); p.textSize = 9f; p.isFakeBoldText = true
                c.drawText("!", 82f, 22f + dy, p); p.isFakeBoldText = false
            }
            else -> {}
        }
    }

    private fun heart(c: Canvas, x: Float, y: Float, size: Float, color: Int) {
        tmp.reset()
        val s = size / 2f
        tmp.moveTo(x, y + s * 0.9f)
        tmp.cubicTo(x - s * 1.6f, y - s * 0.1f, x - s * 0.9f, y - s * 1.4f, x, y - s * 0.5f)
        tmp.cubicTo(x + s * 0.9f, y - s * 1.4f, x + s * 1.6f, y - s * 0.1f, x, y + s * 0.9f)
        tmp.close()
        p.color = color; c.drawPath(tmp, p)
    }
}
