package com.prabhu.kaalam.art

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Kaalam's own characters (original designs). All drawing is code, so colours can be changed freely. */
enum class Mascot(val label: String, val emoji: String, val body: Int, val accent: Int) {
    CUPCAKE("Muffin the cupcake", "🧁", 0xFFF4A261.toInt(), 0xFFFFF1E6.toInt()),
    BALLOON("Bubbles the balloon", "🎈", 0xFFE63946.toInt(), 0xFFFFFFFF.toInt()),
    GIFT("Gifty the gift box", "🎁", 0xFF2A9D8F.toInt(), 0xFFFFD166.toInt()),
    ELEPHANT("Kutti the baby elephant", "🐘", 0xFF9BB1C8.toInt(), 0xFFF4A6C1.toInt()),
}

enum class Motion(val label: String) {
    WAVE("Wave"), WALK("Walk"), RUN("Run"), JUMP("Jump"), DANCE("Dance"),
}

/** Body colour choices offered in the app (0 = the character's own colour). */
val MASCOT_COLORS = intArrayOf(
    0, 0xFFF4A261.toInt(), 0xFFE63946.toInt(), 0xFF2A9D8F.toInt(), 0xFF9BB1C8.toInt(), 0xFF8B5CF6.toInt(),
    0xFFEC4899.toInt(), 0xFF3B82F6.toInt(), 0xFF10B981.toInt(), 0xFFFFC857.toInt(), 0xFF6D4C41.toInt(),
)

object Mascots {
    private const val OUT = 0xFF3A2A2A.toInt()
    private const val SW = 1.8f
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = OUT; strokeWidth = SW; strokeJoin = Paint.Join.ROUND }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val rect = RectF()
    private val path = Path()
    private val lock = Any()

    private fun mix(c: Int, to: Int, f: Float): Int {
        val a = (c ushr 24) and 255
        val r = ((c shr 16) and 255); val g = ((c shr 8) and 255); val b = c and 255
        val r2 = ((to shr 16) and 255); val g2 = ((to shr 8) and 255); val b2 = to and 255
        return (a shl 24) or ((r + (r2 - r) * f).toInt() shl 16) or ((g + (g2 - g) * f).toInt() shl 8) or (b + (b2 - b) * f).toInt()
    }
    fun lighter(c: Int, f: Float = 0.35f) = mix(c, 0xFFFFFFFF.toInt(), f)
    fun darker(c: Int, f: Float = 0.72f) = mix(c, 0xFF000000.toInt(), 1 - f)

    private data class Pose(
        var bob: Float = 0f, var lean: Float = 0f, var legL: Float = 0f, var legR: Float = 0f,
        var armL: Float = 15f, var armR: Float = -15f, var jump: Float = 0f, var squash: Float = 1f,
        var blink: Boolean = false, var mouth: Float = 0f, var trunk: Float = 0f, var ear: Float = 0f,
    )

    private fun pose(m: Motion, t: Float): Pose {
        val p = Pose(blink = (t % 3.3f) < 0.13f)
        val tau = (2 * PI).toFloat()
        when (m) {
            Motion.WAVE -> {
                p.bob = sin(t * tau * 1.1f) * 1.2f
                p.armR = -150f + sin(t * tau * 2.2f) * 25f; p.armL = 12f + sin(t * tau * 1.1f) * 4f
                p.mouth = 0.5f + 0.5f * sin(t * tau * 1.1f); p.trunk = 1f; p.ear = sin(t * tau * 2f) * 12f
            }
            Motion.WALK -> {
                val ph = t * tau * 1.7f; val s = sin(ph)
                p.legL = s * 26; p.legR = -s * 26; p.armL = -s * 28 + 6; p.armR = s * 28 - 6
                p.bob = -abs(cos(ph)) * 2.2f + 1; p.ear = s * 8; p.trunk = 0.3f
            }
            Motion.RUN -> {
                val ph = t * tau * 2.7f; val s = sin(ph)
                p.legL = s * 42; p.legR = -s * 42; p.armL = -s * 55 + 10; p.armR = s * 55 - 10
                p.bob = -abs(cos(ph)) * 4.5f + 2; p.lean = -9f; p.mouth = 0.6f; p.ear = s * 14; p.trunk = 0.6f
            }
            Motion.JUMP -> {
                val period = 1.25f; val q = (t % period) / period
                when {
                    q < 0.18f -> p.squash = 1 - 0.18f * sin(q / 0.18f * PI.toFloat())
                    q < 0.78f -> {
                        val r = (q - 0.18f) / 0.6f
                        p.jump = sin(r * PI.toFloat()) * 34f; p.armL = 150f; p.armR = -150f
                        p.legL = 18f; p.legR = -18f; p.mouth = 0.9f; p.trunk = 1f
                    }
                    else -> p.squash = 1 - 0.12f * sin((q - 0.78f) / 0.22f * PI.toFloat())
                }
            }
            Motion.DANCE -> {
                val ph = t * tau * 1.4f; val s = sin(ph)
                p.lean = s * 10; p.armL = if (s > 0) 130f else 30f; p.armR = if (s > 0) -30f else -130f
                p.legL = max(0f, s) * 30; p.legR = -max(0f, -s) * 30; p.bob = -abs(s) * 3; p.mouth = 0.7f
                p.trunk = if (s > 0) 1f else 0.2f; p.ear = s * 14
            }
        }
        return p
    }

    // ---------------- primitives ----------------

    private fun shade(col: Int, cx: Float, cy: Float, r: Float) {
        fill.color = 0xFF000000.toInt()   // full opacity (the shadow leaves the paint see-through)
        fill.shader = RadialGradient(
            cx - r * 0.35f, cy - r * 0.45f, max(1f, r * 1.6f),
            intArrayOf(lighter(col, 0.45f), col, darker(col, 0.9f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
    }

    private fun oval(c: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, col: Int, outline: Boolean = true, shaded: Boolean = true) {
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
        if (shaded) shade(col, cx, cy, max(rx, ry)) else { fill.shader = null; fill.color = col }
        c.drawOval(rect, fill)
        fill.shader = null
        if (outline) c.drawOval(rect, stroke)
    }

    private fun fillPath(c: Canvas, col: Int, outline: Boolean = true, sx: Float = 0f, sy: Float = 0f, sr: Float = 0f) {
        if (sr > 0) shade(col, sx, sy, sr) else { fill.shader = null; fill.color = col }
        c.drawPath(path, fill)
        fill.shader = null
        if (outline) c.drawPath(path, stroke)
    }

    private fun rrect(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, col: Int) {
        rect.set(l, t, r, b)
        shade(col, (l + r) / 2, (t + b) / 2, max(r - l, b - t) / 2)
        c.drawRoundRect(rect, rad, rad, fill)
        fill.shader = null
        c.drawRoundRect(rect, rad, rad, stroke)
    }

    private fun bar(c: Canvas, l: Float, t: Float, w: Float, h: Float, col: Int) {
        fill.shader = null; fill.color = col
        c.drawRect(l, t, l + w, t + h, fill)
    }

    /** A limb from (x,y); angle in degrees, 0 = straight down. Returns the end point. */
    private fun limb(c: Canvas, x: Float, y: Float, ang: Float, len: Float, w: Float, col: Int, end: Float = 0f, endCol: Int = col): Pair<Float, Float> {
        val a = Math.toRadians(ang.toDouble())
        val ex = x - sin(a).toFloat() * len
        val ey = y + cos(a).toFloat() * len
        line.color = OUT; line.strokeWidth = w + SW * 2; c.drawLine(x, y, ex, ey, line)
        line.color = col; line.strokeWidth = w; c.drawLine(x, y, ex, ey, line)
        if (end > 0) oval(c, ex, ey, end, end, endCol)
        return ex to ey
    }

    private fun face(c: Canvas, cx: Float, cy: Float, sc: Float, blink: Boolean, mouth: Float) {
        for (dx in intArrayOf(-1, 1)) {
            val ex = cx + dx * 7 * sc
            fill.shader = null; fill.color = 0xFF231815.toInt()
            rect.set(ex - 2.6f * sc, cy - 3.4f * sc * (if (blink) 0.12f else 1f), ex + 2.6f * sc, cy + 3.4f * sc * (if (blink) 0.12f else 1f))
            c.drawOval(rect, fill)
            if (!blink) { fill.color = 0xF2FFFFFF.toInt(); c.drawCircle(ex + 0.9f * sc, cy - 1.2f * sc, 0.95f * sc, fill) }
            fill.color = 0x73FF6F8E; c.drawCircle(cx + dx * 12 * sc, cy + 4.5f * sc, 2.6f * sc, fill)
        }
        if (mouth > 0) {
            fill.color = 0xFF8C2B2B.toInt()
            rect.set(cx - 3.6f * sc, cy + 5 * sc - (1.2f + 2.6f * mouth) * sc, cx + 3.6f * sc, cy + 5 * sc + (1.2f + 2.6f * mouth) * sc)
            c.drawArc(rect, 0f, 180f, true, fill)
        } else {
            line.color = 0xFF231815.toInt(); line.strokeWidth = 1.6f * sc
            rect.set(cx - 4 * sc, cy + 2.5f * sc - 4 * sc, cx + 4 * sc, cy + 2.5f * sc + 4 * sc)
            c.drawArc(rect, 20f, 140f, false, line)
        }
    }

    /**
     * Draws a character standing with its feet at (cx, baseY), [size] pixels tall.
     * [t] = seconds (drives the animation). bodyColor/accentColor 0 = the character's own colours.
     */
    fun draw(c: Canvas, m: Mascot, motion: Motion, t: Float, cx: Float, baseY: Float, size: Float, bodyColor: Int = 0, accentColor: Int = 0) =
        synchronized(lock) {
            val body = if (bodyColor != 0) bodyColor else m.body
            val accent = if (accentColor != 0) accentColor else m.accent
            val p = pose(motion, t)
            c.save()
            c.translate(cx, baseY)
            val s = size / 100f
            c.scale(s, s)
            // ground shadow
            val sh = max(0.35f, 1 - p.jump / 60f)
            fill.shader = null; fill.color = ((0.16f * sh * 255).toInt() shl 24)
            rect.set(-26 * sh, -26 * sh * 0.22f, 26 * sh, 26 * sh * 0.22f); c.drawOval(rect, fill)

            c.translate(0f, -p.jump + p.bob)
            c.rotate(p.lean)
            c.scale(1 / sqrt(p.squash), p.squash)
            val shoe = 0xFF5B3A29.toInt()
            val white = 0xFFFFFFFF.toInt()
            when (m) {
                Mascot.CUPCAKE -> {
                    limb(c, -8f, -16f, p.legL, 13f, 6f, lighter(body, 0.1f), 4.2f, shoe)
                    limb(c, 8f, -16f, p.legR, 13f, 6f, lighter(body, 0.1f), 4.2f, shoe)
                    path.reset(); path.moveTo(-18f, -14f); path.lineTo(18f, -14f); path.lineTo(24f, -44f); path.lineTo(-24f, -44f); path.close()
                    fillPath(c, body, true, 0f, -30f, 26f)
                    line.color = darker(body, 0.8f); line.strokeWidth = 1.3f
                    for (x in floatArrayOf(-12f, -4f, 4f, 12f)) c.drawLine(x * 0.82f, -15f, x * 1.08f, -43f, line)
                    for (b in arrayOf(floatArrayOf(-18f, -49f, 10f), floatArrayOf(-6f, -55f, 12f), floatArrayOf(8f, -54f, 12f), floatArrayOf(19f, -48f, 9f), floatArrayOf(0f, -64f, 10f)))
                        oval(c, b[0], b[1], b[2], b[2], accent)
                    oval(c, -8f, -53f, 14f, 9f, accent, outline = false); oval(c, 8f, -52f, 14f, 9f, accent, outline = false)
                    val spr = arrayOf(floatArrayOf(-12f, -56f, 30f), floatArrayOf(4f, -60f, -20f), floatArrayOf(12f, -50f, 60f), floatArrayOf(-4f, -49f, 10f), floatArrayOf(-16f, -48f, -40f))
                    val sprCol = intArrayOf(0xFFFF5C8A.toInt(), 0xFF5BC0EB.toInt(), 0xFFFFD23F.toInt(), 0xFF7BD389.toInt(), 0xFF9B5DE5.toInt())
                    spr.forEachIndexed { i, q ->
                        c.save(); c.translate(q[0], q[1]); c.rotate(q[2]); bar(c, -2.2f, -0.8f, 4.4f, 1.6f, sprCol[i]); c.restore()
                    }
                    oval(c, 3f, -76f, 5.5f, 5.5f, 0xFFE63946.toInt())
                    path.reset(); path.moveTo(3f, -81f); path.cubicTo(4f, -86f, 8f, -87f, 10f, -88f)
                    stroke.strokeWidth = 1.6f; c.drawPath(path, stroke); stroke.strokeWidth = SW
                    limb(c, -21f, -34f, p.armL, 15f, 4.5f, body, 3.6f, white)
                    limb(c, 21f, -34f, p.armR, 15f, 4.5f, body, 3.6f, white)
                    face(c, 0f, -30f, 1f, p.blink, p.mouth)
                }
                Mascot.BALLOON -> {
                    val sway = sin(t * 2 * PI.toFloat() * 0.9f) * 6f
                    line.color = 0xFF8A7D72.toInt(); line.strokeWidth = 1.4f
                    path.reset(); path.moveTo(0f, -27f); path.cubicTo(sway, -18f, -sway, -8f, sway * 0.5f, 0f); c.drawPath(path, line)
                    path.reset(); path.moveTo(-4f, -26f); path.lineTo(4f, -26f); path.lineTo(0f, -31f); path.close()
                    fillPath(c, darker(body, 0.85f))
                    oval(c, 0f, -60f, 26f, 31f, body)
                    c.save(); c.translate(-11f, -74f); c.rotate(-30f); fill.shader = null; fill.color = 0x8CFFFFFF.toInt()
                    rect.set(-4f, -8f, 4f, 8f); c.drawOval(rect, fill); c.restore()
                    limb(c, -23f, -52f, p.armL, 14f, 4f, body, 3.4f, white)
                    limb(c, 23f, -52f, p.armR, 14f, 4f, body, 3.4f, white)
                    face(c, 0f, -56f, 1f, p.blink, p.mouth)
                }
                Mascot.GIFT -> {
                    limb(c, -10f, -16f, p.legL, 13f, 6f, darker(body, 0.85f), 4.2f, shoe)
                    limb(c, 10f, -16f, p.legR, 13f, 6f, darker(body, 0.85f), 4.2f, shoe)
                    rrect(c, -23f, -50f, 23f, -14f, 3f, body)
                    bar(c, -23f, -25f, 46f, 6f, accent)
                    bar(c, -3.5f, -50f, 7f, 36f, accent)
                    rrect(c, -26f, -57f, 26f, -48f, 3f, darker(body, 0.9f))
                    bar(c, -3.5f, -57f, 7f, 9f, accent)
                    val wob = sin(t * 2 * PI.toFloat() * 1.5f) * 6f
                    for (d in intArrayOf(-1, 1)) {
                        c.save(); c.translate(0f, -59f); c.rotate(d * (35f + wob)); c.translate(d * 8f, 0f)
                        oval(c, 0f, 0f, 9f, 5.5f, accent, shaded = false); c.restore()
                    }
                    oval(c, 0f, -59f, 3.6f, 3.6f, darker(accent, 0.85f), shaded = false)
                    limb(c, -23f, -36f, p.armL, 15f, 4.5f, body, 3.6f, white)
                    limb(c, 23f, -36f, p.armR, 15f, 4.5f, body, 3.6f, white)
                    face(c, 0f, -37f, 0.95f, p.blink, p.mouth)
                }
                Mascot.ELEPHANT -> {
                    val skin = body
                    limb(c, -14f, -18f, p.legR * 0.5f, 12f, 9f, darker(skin, 0.88f))
                    limb(c, 14f, -18f, p.legL * 0.5f, 12f, 9f, darker(skin, 0.88f))
                    oval(c, -24f, -34f, 3f, 3f, darker(skin, 0.8f), outline = false, shaded = false)
                    oval(c, 0f, -32f, 25f, 19f, skin)
                    for ((x, ang) in listOf(-8f to p.legL * 0.5f, 10f to p.legR * 0.5f)) {
                        val (ex, ey) = limb(c, x, -20f, ang, 13f, 10f, skin)
                        oval(c, ex, ey + 1f, 5.5f, 2.4f, 0xFFF3E9DC.toInt(), outline = false, shaded = false)
                    }
                    c.save(); c.translate(-6f, -58f); c.rotate(-10f + p.ear)
                    oval(c, 0f, 0f, 14f, 18f, skin)
                    oval(c, 0f, 0f, 8.5f, 12f, accent, outline = false, shaded = false)
                    c.restore()
                    oval(c, 10f, -58f, 19f, 18f, skin)
                    val up = p.trunk
                    val ex = 30f + up * 4f; val ey = -40f - up * 34f
                    path.reset(); path.moveTo(24f, -54f); path.cubicTo(28f, -50f + up * 2f, 36f, -46f - up * 20f, ex, ey)
                    line.color = OUT; line.strokeWidth = 9f + SW * 2; c.drawPath(path, line)
                    line.color = skin; line.strokeWidth = 9f; c.drawPath(path, line)
                    path.reset(); path.moveTo(21f, -47f); path.cubicTo(24f, -43f, 27f, -42f, 29f, -42f)
                    line.color = white; line.strokeWidth = 2.6f; c.drawPath(path, line)
                    for (dx in floatArrayOf(4f, 15f)) {
                        fill.shader = null; fill.color = 0xFF231815.toInt()
                        val ry = 3.2f * (if (p.blink) 0.12f else 1f)
                        rect.set(dx - 2.4f, -62f - ry, dx + 2.4f, -62f + ry); c.drawOval(rect, fill)
                        if (!p.blink) { fill.color = 0xF2FFFFFF.toInt(); c.drawCircle(dx + 0.8f, -63.2f, 0.9f, fill) }
                    }
                    fill.color = 0x73FF6F8E; c.drawCircle(1f, -55f, 2.6f, fill)
                    path.reset(); path.moveTo(2f, -74f); path.lineTo(16f, -74f); path.lineTo(9f, -86f); path.close()
                    fillPath(c, accent)
                    oval(c, 9f, -87f, 2.4f, 2.4f, 0xFFFFD23F.toInt(), shaded = false)
                }
            }
            c.restore()
        }
}
