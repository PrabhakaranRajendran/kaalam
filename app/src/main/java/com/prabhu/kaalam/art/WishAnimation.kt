package com.prabhu.kaalam.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.core.content.res.ResourcesCompat
import com.prabhu.kaalam.R
import com.prabhu.kaalam.data.Event
import com.prabhu.kaalam.data.Person
import com.prabhu.kaalam.wish.PhotoStore
import com.prabhu.kaalam.wish.WishCard
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class Effect(val label: String, val emoji: String) {
    CONFETTI("Confetti", "🎊"), BALLOONS("Balloons", "🎈"), FIREWORKS("Fireworks", "🎆"),
    HEARTS("Hearts", "💕"), PETALS("Flower petals", "🌸"), STARS("Twinkles", "✨"),
}

/** Everything the person can change about an animated wish. */
data class WishStyle(
    val theme: WishCard.Theme,
    val effect: Effect,
    val character: String,
    val motion: Motion,
    val title: String,
    val seconds: Int = 8,
)

/**
 * The animated greeting: draws one frame for any time t. The same code draws the live preview
 * in the app and every frame of the MP4 sent on WhatsApp.
 * Design size 720 × 896 (4:5); [draw] scales to whatever canvas it gets.
 */
class WishAnimation(
    private val ctx: Context,
    private val person: Person,
    private val event: Event,
    private val next: LocalDate?,
    val style: WishStyle,
    private val from: String,
) {
    companion object { const val W = 720; const val H = 896 }

    private val bold: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    private val medium: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_medium) }.getOrNull() ?: Typeface.DEFAULT
    private val regular: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_regular) }.getOrNull() ?: Typeface.DEFAULT
    private val photo: Bitmap? = PhotoStore.bitmap(ctx, person)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val path = Path()
    private val rect = RectF()
    private val accent = style.theme.accent.toInt()
    private val bg = Paint().apply {
        shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), this@WishAnimation.style.theme.top.toInt(), this@WishAnimation.style.theme.bottom.toInt(), Shader.TileMode.CLAMP)
    }
    private val headline = style.title.ifBlank { WishCard.headline(event) }
    private val countLine = WishCard.countLine(event, next)
    private val dateLine = next?.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH))
    private val initials = person.name.trim().firstOrNull()?.uppercase() ?: "?"

    // Particles are fixed per person so the preview and the video look the same.
    private val rnd = Random(person.id.hashCode() * 31 + style.effect.ordinal)
    private val parts = Array(90) { FloatArray(8) { rnd.nextFloat() } }
    private val palette = intArrayOf(accent, 0xFFFFFFFF.toInt(), 0xFFFF5C8A.toInt(), 0xFF5BC0EB.toInt(), 0xFFFFD23F.toInt(), 0xFF7BD389.toInt(), 0xFFB388FF.toInt())

    private fun ease(x: Float): Float { val c1 = 1.70158f; val c3 = c1 + 1; val y = x - 1; return 1 + c3 * y * y * y + c1 * y * y }
    private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
    private fun appear(t: Float, start: Float, len: Float = 0.6f) = clamp01((t - start) / len)

    @Synchronized
    fun draw(c: Canvas, t: Float, width: Int = W, height: Int = H) {
        c.save()
        c.scale(width / W.toFloat(), height / H.toFloat())
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), bg)
        rays(c, t)
        effect(c, t, behind = true)
        photoCircle(c, t)
        texts(c, t)
        character(c, t)
        effect(c, t, behind = false)
        c.restore()
    }

    private fun rays(c: Canvas, t: Float) {
        p.shader = null; p.color = 0x0FFFFFFF
        c.save(); c.rotate(t * 8f, W / 2f, 270f)
        for (i in 0 until 12) {
            path.reset(); path.moveTo(W / 2f, 270f)
            val a1 = Math.toRadians(i * 30.0); val a2 = Math.toRadians(i * 30.0 + 12)
            path.lineTo(W / 2f + 1200 * cos(a1).toFloat(), 270f + 1200 * sin(a1).toFloat())
            path.lineTo(W / 2f + 1200 * cos(a2).toFloat(), 270f + 1200 * sin(a2).toFloat()); path.close()
            c.drawPath(path, p)
        }
        c.restore()
    }

    private fun photoCircle(c: Canvas, t: Float) {
        val k = ease(appear(t, 0.15f, 0.75f))
        if (k <= 0f) return
        val pulse = 1f + 0.015f * sin(t * 2 * PI.toFloat() * 0.8f)
        val r = 150f * k * pulse
        val cx = W / 2f; val cy = 270f
        p.shader = RadialGradient(cx, cy, r * 1.7f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * 1.7f, p); p.shader = null
        if (photo != null) {
            val sh = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val s = 2 * r / photo.width
            sh.setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate(cx - r, cy - r) })
            p.shader = sh; c.drawCircle(cx, cy, r, p); p.shader = null
        } else {
            p.color = WishCardColors.avatar(person.color); c.drawCircle(cx, cy, r, p)
            text.typeface = bold; text.textSize = 150f * k; text.color = 0xFFFFFFFF.toInt()
            c.drawText(initials, cx, cy - (text.descent() + text.ascent()) / 2, text)
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 10f; p.color = 0xFFFFFFFF.toInt()
        c.drawCircle(cx, cy, r, p); p.style = Paint.Style.FILL
        val kb = ease(appear(t, 0.8f, 0.5f))
        if (kb > 0) {
            val bx = cx + r * 0.72f; val by = cy + r * 0.72f
            p.color = 0xFFFFFFFF.toInt(); c.drawCircle(bx, by, 52f * kb, p)
            text.typeface = Typeface.DEFAULT; text.textSize = 62f * kb
            c.save(); c.rotate(sin(t * 4f) * 10f, bx, by)
            c.drawText(event.type.emoji, bx, by - (text.descent() + text.ascent()) / 2, text)
            c.restore()
        }
    }

    private fun line(c: Canvas, s: String, y: Float, tf: Typeface, size: Float, color: Int, a: Float) {
        if (a <= 0f) return
        text.typeface = tf; text.textSize = size; text.color = color
        while (text.measureText(s) > W - 80 && text.textSize > 22f) text.textSize -= 2f
        text.alpha = (255 * a * ((color ushr 24) / 255f)).toInt()
        c.drawText(s, W / 2f, y + (1 - a) * 30f, text)
        text.alpha = 255
    }

    private fun texts(c: Canvas, t: Float) {
        val a1 = appear(t, 0.8f)
        if (a1 > 0) {
            c.save(); val sc = 0.85f + 0.15f * ease(a1); c.scale(sc, sc, W / 2f, 520f)
            line(c, headline, 520f, bold, 62f, 0xFFFFFFFF.toInt(), a1); c.restore()
        }
        line(c, person.name.trim(), 588f, bold, 50f, accent, appear(t, 1.3f))
        countLine?.let { line(c, it, 638f, medium, 32f, 0xEEFFFFFF.toInt(), appear(t, 1.8f)) }
        dateLine?.let { line(c, it, 676f, regular, 24f, 0xB3FFFFFF.toInt(), appear(t, 2.2f)) }
        if (from.isNotBlank()) line(c, "With love, ${from.trim()}", 726f, medium, 28f, 0xFFFFFFFF.toInt(), appear(t, 3.0f))
    }

    private fun character(c: Canvas, t: Float) {
        if (Characters.parse(style.character) is Characters.Ref.Nothing) return
        val size = 150f; val base = 888f
        val enterEnd = 2.0f
        if (t < enterEnd) {
            // walks in from the left
            val x = -90f + (110f + 90f) * clamp01(t / enterEnd)
            Characters.draw(ctx, c, style.character, if (style.motion == Motion.RUN) Motion.RUN else Motion.WALK, t, x, base, size)
            return
        }
        when (style.motion) {
            Motion.WALK, Motion.RUN -> {
                // back and forth along the bottom
                val speed = if (style.motion == Motion.RUN) 260f else 140f
                val span = W - 200f
                val d = (t - enterEnd) * speed
                val leg = (d / span).toInt()
                val off = d % span
                val goingRight = leg % 2 == 0
                val x = if (goingRight) 100f + off else 100f + span - off
                Characters.draw(ctx, c, style.character, style.motion, t, x, base, size, flip = !goingRight)
            }
            else -> Characters.draw(ctx, c, style.character, style.motion, t, 110f, base, size)
        }
    }

    // ---------------- effects ----------------

    private var ew = W.toFloat()
    private var eh = H.toFloat()

    /** Draws only the effect (confetti, petals…) over an area of [width] × [height] — used on top of your own videos. */
    @Synchronized
    fun drawEffectOnly(c: Canvas, t: Float, width: Float, height: Float) {
        ew = width; eh = height
        try { effect(c, t, behind = true); effect(c, t, behind = false) } finally { ew = W.toFloat(); eh = H.toFloat() }
    }

    private fun effect(c: Canvas, t: Float, behind: Boolean) {
        when (style.effect) {
            Effect.CONFETTI -> if (!behind) confetti(c, t)
            Effect.BALLOONS -> if (behind) balloons(c, t)
            Effect.FIREWORKS -> if (behind) fireworks(c, t)
            Effect.HEARTS -> if (!behind) hearts(c, t)
            Effect.PETALS -> if (!behind) petals(c, t)
            Effect.STARS -> if (behind) stars(c, t)
        }
    }

    private fun confetti(c: Canvas, t: Float) {
        for (i in 0 until 80) {
            val q = parts[i]
            val speed = 140f + q[1] * 160f
            val y = ((q[2] * (eh + 100)) + t * speed) % (eh + 100) - 50
            val x = q[0] * ew + sin(t * (1 + q[3] * 2) + q[4] * 6) * 26
            p.color = palette[(q[5] * palette.size).toInt().coerceAtMost(palette.size - 1)]
            c.save(); c.translate(x, y); c.rotate(t * (120 + q[6] * 240) + q[7] * 360)
            c.scale(1f, cos(t * (3 + q[3] * 4)).let { if (it in -0.15f..0.15f) 0.15f else it })
            if (i % 3 == 0) c.drawCircle(0f, 0f, 5f, p) else c.drawRect(-7f, -3.5f, 7f, 3.5f, p)
            c.restore()
        }
    }

    private fun balloons(c: Canvas, t: Float) {
        for (i in 0 until 14) {
            val q = parts[i]
            val speed = 60f + q[1] * 70f
            val y = eh + 120 - ((q[2] * (eh + 260)) + t * speed) % (eh + 260)
            val x = q[0] * ew + sin(t * 1.2f + q[4] * 6) * 18
            val r = 26f + q[3] * 16f
            val col = palette[2 + (q[5] * 5).toInt().coerceAtMost(4)]
            p.color = 0x99FFFFFF.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 2f
            path.reset(); path.moveTo(x, y + r * 1.2f); path.quadTo(x + 10 * sin(t * 2 + i), y + r * 2.2f, x, y + r * 3.2f); c.drawPath(path, p)
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(x - r * 0.35f, y - r * 0.45f, r * 1.4f, Mascots.lighter(col, 0.5f), col, Shader.TileMode.CLAMP)
            rect.set(x - r, y - r * 1.2f, x + r, y + r * 1.2f); c.drawOval(rect, p); p.shader = null
            p.color = col; path.reset(); path.moveTo(x - 5, y + r * 1.25f); path.lineTo(x + 5, y + r * 1.25f); path.lineTo(x, y + r * 1.1f); path.close(); c.drawPath(path, p)
        }
    }

    private fun fireworks(c: Canvas, t: Float) {
        val period = 1.1f
        for (k in 0 until 3) {
            val tt = t + k * period / 3
            val n = (tt / period).toInt()
            val local = (tt % period) / period
            val r2 = Random(person.id.hashCode() + n * 7 + k * 101)
            val cx = 80f + r2.nextFloat() * (ew - 160); val cy = 70f + r2.nextFloat() * 300
            val col = palette[r2.nextInt(palette.size)]
            val alpha = (1 - local).pow(1.3f)
            p.color = col; p.alpha = (255 * alpha).toInt()
            for (i in 0 until 26) {
                val ang = i / 26f * 2 * PI.toFloat()
                val d = 150f * (1 - (1 - local).pow(3))
                val x = cx + cos(ang) * d; val y = cy + sin(ang) * d + local * local * 60
                c.drawCircle(x, y, 4.5f * (1 - local * 0.6f), p)
            }
            p.alpha = 255
        }
    }

    private fun heartPath(x: Float, y: Float, s: Float) {
        path.reset()
        path.moveTo(x, y + s * 0.35f)
        path.cubicTo(x - s * 1.1f, y - s * 0.4f, x - s * 0.45f, y - s * 1.1f, x, y - s * 0.45f)
        path.cubicTo(x + s * 0.45f, y - s * 1.1f, x + s * 1.1f, y - s * 0.4f, x, y + s * 0.35f)
        path.close()
    }

    private fun hearts(c: Canvas, t: Float) {
        for (i in 0 until 26) {
            val q = parts[i]
            val speed = 70f + q[1] * 90f
            val y = eh + 40 - ((q[2] * (eh + 80)) + t * speed) % (eh + 80)
            val x = q[0] * ew + sin(t * 1.6f + q[4] * 6) * 22
            val s = 14f + q[3] * 16f
            p.color = if (i % 3 == 0) 0xFFFFFFFF.toInt() else 0xFFFF5C8A.toInt()
            p.alpha = (230 * clamp01(y / (eh * 0.6f))).toInt()
            heartPath(x, y, s); c.drawPath(path, p); p.alpha = 255
        }
    }

    private fun petals(c: Canvas, t: Float) {
        val cols = intArrayOf(0xFFFF8FAB.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFB703.toInt(), 0xFFF72585.toInt())
        for (i in 0 until 55) {
            val q = parts[i]
            val speed = 70f + q[1] * 80f
            val y = ((q[2] * (eh + 100)) + t * speed) % (eh + 100) - 50
            val x = q[0] * ew + sin(t * 1.3f + q[4] * 6) * 40
            p.color = cols[(q[5] * 4).toInt().coerceAtMost(3)]
            c.save(); c.translate(x, y); c.rotate(t * (60 + q[6] * 120) + q[7] * 360)
            c.scale(1f, 0.35f + 0.65f * kotlin.math.abs(cos(t * 2 + q[3] * 5)))
            rect.set(-9f, -5f, 9f, 5f); c.drawOval(rect, p)
            c.restore()
        }
    }

    private fun stars(c: Canvas, t: Float) {
        for (i in 0 until 60) {
            val q = parts[i]
            val x = q[0] * ew; val y = q[2] * eh * 0.95f
            val a = 0.25f + 0.75f * (0.5f + 0.5f * sin(t * (2 + q[1] * 4) + q[4] * 6))
            p.color = if (i % 4 == 0) accent else 0xFFFFFFFF.toInt(); p.alpha = (255 * a).toInt()
            val s = 3f + q[3] * 6f
            path.reset(); path.moveTo(x, y - s * 2); path.quadTo(x, y, x + s * 2, y); path.quadTo(x, y, x, y + s * 2); path.quadTo(x, y, x - s * 2, y); path.quadTo(x, y, x, y - s * 2)
            c.drawPath(path, p)
        }
        p.alpha = 255
    }
}

private object WishCardColors {
    private val c = intArrayOf(0xFFFF7A59.toInt(), 0xFF8B5CF6.toInt(), 0xFFF5A524.toInt(), 0xFF14A3A0.toInt(), 0xFF3B82F6.toInt(), 0xFFEC4899.toInt(), 0xFF10B981.toInt(), 0xFF6366F1.toInt())
    fun avatar(i: Int) = c[((i % c.size) + c.size) % c.size]
}

/** Turns a [WishAnimation] into an MP4 video (H.264), entirely on the phone. */
object VideoExporter {
    fun export(anim: WishAnimation, out: File, fps: Int = 30, progress: (Float) -> Unit = {}) {
        val w = WishAnimation.W; val h = WishAnimation.H
        val total = anim.style.seconds * fps
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 5_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            codec.start()
            out.delete()
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1
            var started = false
            var written = 0
            val info = MediaCodec.BufferInfo()

            fun drain(end: Boolean) {
                var idle = 0
                while (true) {
                    val idx = codec.dequeueOutputBuffer(info, if (end) 20_000 else 0)
                    when {
                        idx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!end) return
                            if (++idle > 150) return  // ~3 s safety stop
                        }
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer!!.addTrack(codec.outputFormat); muxer!!.start(); started = true
                        }
                        idx >= 0 -> {
                            val buf = codec.getOutputBuffer(idx)
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            if (info.size > 0 && started && buf != null) {
                                // Our own clock: frame n is shown at n / fps seconds.
                                info.presentationTimeUs = written * 1_000_000L / fps
                                written++
                                buf.position(info.offset); buf.limit(info.offset + info.size)
                                muxer!!.writeSampleData(track, buf, info)
                            }
                            codec.releaseOutputBuffer(idx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
            }

            for (i in 0 until total) {
                val canvas = surface.lockHardwareCanvas()
                try { anim.draw(canvas, i / fps.toFloat(), w, h) } finally { surface.unlockCanvasAndPost(canvas) }
                drain(false)
                progress((i + 1) / total.toFloat())
            }
            codec.signalEndOfInputStream()
            drain(true)
            surface.release()
            check(written > total / 2) { "The video came out too short" }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }
}
