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
    // Solid, softly shaded fur (lit from the top-left) so Miu looks like a real little toy cat, not glass.
    private val headShader = RadialGradient(38f, 22f, 52f, intArrayOf(0xFF8CFCFF.toInt(), 0xFF3CC4FF.toInt(), 0xFF1F7CF2.toInt(), 0xFF1650C8.toInt()), floatArrayOf(0f, 0.35f, 0.75f, 1f), Shader.TileMode.CLAMP)
    private val headShade = LinearGradient(0f, 44f, 0f, 63f, 0x00000000, 0x33061A66, Shader.TileMode.CLAMP)
    private val bodyShader = RadialGradient(42f, 62f, 40f, intArrayOf(0xFF52D6FF.toInt(), 0xFF2A8DF5.toInt(), 0xFF1650C8.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    private val tailShader = LinearGradient(0f, 0f, 18f, -28f, 0xFF1B62D8.toInt(), 0xFF4FD2FF.toInt(), Shader.TileMode.CLAMP)
    private val bellyShader = RadialGradient(50f, 76f, 12f, intArrayOf(0xFF7FD6FF.toInt(), 0xFF5BB8FA.toInt(), 0xFF3A97F2.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
    private val pawShader = LinearGradient(0f, 86f, 0f, 95f, 0xFFB5F5FF.toInt(), 0xFF63C9FF.toInt(), Shader.TileMode.CLAMP)
    private val glowShader = RadialGradient(50f, 50f, 50f, intArrayOf(0x226FF3FF, 0x0C6FF3FF, 0x006FF3FF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    private val irisShader = RadialGradient(0f, 0f, 6.5f, intArrayOf(0xFF2A3F9E.toInt(), 0xFF101A4E.toInt(), 0xFF060A24.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
    private val path = Path()
    private val tmp = Path()
    private val m = Matrix()
    private val r = RectF()

    fun draw(c: Canvas, w: Float, h: Float, feel: Feel, act: Act, t: Float, level: Float, body: Boolean = true, glow: Boolean = true, outfit: String = "none") {
        val boxH = if (body) 100f else 64f
        val s = min(w / 100f, h / boxH)
        c.save()
        c.translate((w - 100f * s) / 2f, (h - boxH * s) / 2f)
        c.scale(s, s)

        if (glow) {
            c.save(); c.translate(0f, if (body) 0f else -16f)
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
            // soft fur belly (opaque)
            p.shader = bellyShader; r.set(39f, 66f, 61f, 90f); c.drawOval(r, p); p.shader = null
            // shadow the head casts on the body
            p.color = 0x2A061A66; r.set(30f, 57f, 70f, 66f); c.drawOval(r, p)
            // paws
            p.shader = pawShader
            r.set(34f, 87f, 47.5f, 95f); c.drawOval(r, p)
            r.set(52.5f, 87f, 66f, 95f); c.drawOval(r, p)
            p.shader = null
            p.color = 0x66164AB0; p.style = Paint.Style.STROKE; p.strokeWidth = 0.7f; p.strokeCap = Paint.Cap.ROUND
            for (x in listOf(39f, 42.5f, 57.5f, 61f)) c.drawLine(x, 92.5f, x, 94.3f, p)
            p.style = Paint.Style.FILL
            c.restore()
        }

        // ---- head ----
        c.save()
        if (!body) c.translate(0f, -3f)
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
        p.shader = headShader; c.drawPath(path, p)
        p.shader = headShade; c.drawPath(path, p); p.shader = null

        drawWhiskers(c, t)
        drawEyes(c, feel, act, t)
        // blush
        val shy = feel == Feel.SHY || feel == Feel.LOVE
        p.color = if (shy) 0xDDFF8FB1.toInt() else 0x99FF8FB1.toInt()
        val bw = if (shy) 5.6f else 4.6f
        r.set(29.5f - bw, 55f, 29.5f + bw, 59.4f); c.drawOval(r, p)
        r.set(70.5f - bw, 55f, 70.5f + bw, 59.4f); c.drawOval(r, p)
        drawMouth(c, feel, talking, amp)
        drawOutfit(c, outfit, t)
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
            else -> 13f to 1.9f
        }
        val w1 = sin(t * speed)
        val w2 = sin(t * speed - 1.2f)
        c.save()
        c.translate(69f, 87f)
        c.rotate(w1 * amp * 0.6f)
        path.reset()
        path.moveTo(0f, 0f)
        path.cubicTo(13f, -2f, 19f + w2 * 4f, -12f, 16f + w2 * 6f, -24f)
        path.cubicTo(15f + w2 * 7f, -28f, 19f + w2 * 8f, -31f, 21f + w2 * 8f, -28f + w1 * 1.5f)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6.5f; p.strokeCap = Paint.Cap.ROUND
        p.shader = tailShader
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
        p.shader = null; p.color = 0xFFFF9CC6.toInt()
        tmp.reset(); tmp.moveTo(26f, 31f); tmp.lineTo(27.3f, 14f); tmp.lineTo(38f, 27f); tmp.close(); tmp.transform(m); c.drawPath(tmp, p)
        p.shader = headShader
        earPath(false, path)
        m.reset(); m.setRotate(rot, 70f, 32f); m.postTranslate(0f, lift); path.transform(m)
        c.drawPath(path, p)
        p.shader = null; p.color = 0xFFFF9CC6.toInt()
        tmp.reset(); tmp.moveTo(61f, 28f); tmp.lineTo(75.5f, 17f); tmp.lineTo(76.5f, 33f); tmp.close(); tmp.transform(m); c.drawPath(tmp, p)
        p.shader = null
    }

    private fun drawWhiskers(c: Canvas, t: Float) {
        p.color = 0xEEBFFBFF.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.strokeCap = Paint.Cap.ROUND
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
        val seg = (t / 2.1f).toInt()
        val k = ((t % 2.1f) / 0.22f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        fun h(n: Int, salt: Int) = (sin((n * 12.9898f + salt * 78.233f)) * 43758.547f).let { it - kotlin.math.floor(it) } * 2f - 1f
        var lx = (h(seg - 1, 1) + (h(seg, 1) - h(seg - 1, 1)) * k) * 0.95f
        var ly = (h(seg - 1, 2) + (h(seg, 2) - h(seg - 1, 2)) * k) * 0.55f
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
                        c.save(); c.translate(px, py); c.scale(prx / 5.1f, pry / 6.5f)
                        p.shader = irisShader; r.set(-5.1f, -6.5f, 5.1f, 6.5f); c.drawOval(r, p); p.shader = null
                        c.restore()
                        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(px - 1.5f, py - 2.6f, 1.7f, p)
                        p.color = 0xBBFFFFFF.toInt(); c.drawCircle(px + 1.6f, py + 2.3f, 0.8f, p)
                    }
                    // a little shade under the upper lid makes the eye round and real
                    p.color = 0x14061A66; r.set(cx - rad * 0.9f, cy - rad * o, cx + rad * 0.9f, cy - rad * o * 0.62f); c.drawOval(r, p)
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
        val dy = if (body) 0f else -3f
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

    private fun drawOutfit(c: Canvas, outfit: String, t: Float) {
        when (outfit) {
            "bow" -> {
                p.color = 0xFFFF6FA3.toInt()
                tmp.reset(); tmp.moveTo(68f, 27f); tmp.lineTo(61f, 22f); tmp.lineTo(61f, 32f); tmp.close(); c.drawPath(tmp, p)
                tmp.reset(); tmp.moveTo(68f, 27f); tmp.lineTo(75f, 22f); tmp.lineTo(75f, 32f); tmp.close(); c.drawPath(tmp, p)
                p.color = 0xFFFF9CC6.toInt(); c.drawCircle(68f, 27f, 2.2f, p)
            }
            "glasses" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f; p.color = 0xFF1A2050.toInt(); p.strokeCap = Paint.Cap.ROUND
                c.drawCircle(35.5f, 43.8f, 13.2f, p); c.drawCircle(64.5f, 43.8f, 13.2f, p)
                c.drawLine(48.7f, 42.5f, 51.3f, 42.5f, p)
                c.drawLine(22.3f, 42f, 18.5f, 40f, p); c.drawLine(77.7f, 42f, 81.5f, 40f, p)
                p.style = Paint.Style.FILL
                p.color = 0x22FFFFFF; c.drawCircle(31f, 39f, 3f, p); c.drawCircle(60f, 39f, 3f, p)
            }
            "hat" -> {
                tmp.reset(); tmp.moveTo(31f, 29f); tmp.cubicTo(32f, 10f, 68f, 10f, 69f, 29f); tmp.close()
                p.color = 0xFFFF7A6B.toInt(); c.drawPath(tmp, p)
                p.color = 0x33FFFFFF; r.set(37f, 15f, 47f, 22f); c.drawOval(r, p)
                p.color = 0xFFF4F7FF.toInt(); r.set(29f, 25.5f, 71f, 31f); c.drawRoundRect(r, 2.7f, 2.7f, p)
                c.drawCircle(50f, 11f + sin(t * 3f) * 0.4f, 3.4f, p)
            }
            "headphones" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.6f; p.color = 0xFF2A2D45.toInt(); p.strokeCap = Paint.Cap.ROUND
                r.set(17f, 6f, 83f, 70f); c.drawArc(r, 195f, 150f, false, p)
                p.style = Paint.Style.FILL
                p.color = 0xFF2A2D45.toInt(); r.set(12f, 35f, 22f, 51f); c.drawRoundRect(r, 4f, 4f, p); r.set(78f, 35f, 88f, 51f); c.drawRoundRect(r, 4f, 4f, p)
                p.color = 0xFFFF8FB1.toInt(); r.set(14f, 38f, 20f, 48f); c.drawRoundRect(r, 3f, 3f, p); r.set(80f, 38f, 86f, 48f); c.drawRoundRect(r, 3f, 3f, p)
            }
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
