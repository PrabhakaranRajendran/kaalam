package com.prabhu.kaalam.wish

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.BitmapShader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import com.prabhu.kaalam.R
import com.prabhu.kaalam.art.WishAnimation
import com.prabhu.kaalam.data.Event
import com.prabhu.kaalam.data.Person
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * "My wish videos": your own videos (for example made with Gemini) kept in Kaalam.
 * When wishing, Kaalam can put the greeting, name, age, photo and an effect on top,
 * keeping the video's own sound, and send it on WhatsApp.
 */
object WishVideos {
    data class Video(val id: String, val name: String, val kind: String, val file: File, val durationMs: Long, val width: Int, val height: Int)

    /** kind: "any", "birthday", "anniversary", "custom", "star" */
    private fun root(ctx: Context) = File(ctx.filesDir, "wishvideos").apply { mkdirs() }

    fun list(ctx: Context): List<Video> = (root(ctx).listFiles()?.toList() ?: emptyList())
        .filter { it.isDirectory && File(it, "meta.json").exists() && File(it, "video.mp4").exists() }
        .sortedByDescending { it.lastModified() }
        .mapNotNull { d ->
            runCatching {
                val m = JSONObject(File(d, "meta.json").readText())
                Video(d.name, m.optString("name", "My video"), m.optString("kind", "any"), File(d, "video.mp4"),
                    m.optLong("duration"), m.optInt("w"), m.optInt("h"))
            }.getOrNull()
        }

    fun import(ctx: Context, uri: Uri, name: String, kind: String): Video {
        val id = "v" + System.currentTimeMillis()
        val dir = File(root(ctx), id).apply { mkdirs() }
        val f = File(dir, "video.mp4")
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } } ?: error("Couldn't open the video")
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(f.absolutePath)
                val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: error("Not a video")
                var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                var h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
                File(dir, "meta.json").writeText(JSONObject().put("name", name).put("kind", kind).put("duration", dur).put("w", w).put("h", h).toString())
                r.getFrameAtTime(min(1_500_000L, dur * 500), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { b ->
                    val s = 360f / max(b.width, b.height)
                    val t = Bitmap.createScaledBitmap(b, max(1, (b.width * s).toInt()), max(1, (b.height * s).toInt()), true)
                    File(dir, "thumb.jpg").outputStream().use { t.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                }
                return Video(id, name, kind, f, dur, w, h)
            } finally { runCatching { r.release() } }
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    fun thumbnail(v: Video): Bitmap? = runCatching {
        android.graphics.BitmapFactory.decodeFile(File(v.file.parentFile, "thumb.jpg").absolutePath)
    }.getOrNull()

    fun delete(v: Video) { v.file.parentFile?.deleteRecursively() }

    fun update(v: Video, name: String, kind: String) {
        val f = File(v.file.parentFile, "meta.json")
        runCatching { f.writeText(JSONObject(f.readText()).put("name", name).put("kind", kind).toString()) }
    }

    /** One frame from the video (for the preview). */
    fun frameAt(v: Video, ms: Long): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(v.file.absolutePath)
            r.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (_: Exception) { null } finally { runCatching { r.release() } }
    }
}

/** What goes on top of your video. */
class VideoOverlay(
    ctx: Context,
    private val person: Person,
    private val event: Event,
    private val next: LocalDate?,
    private val title: String,
    private val from: String,
    private val theme: WishCard.Theme,
    private val showText: Boolean,
    private val showPhoto: Boolean,
    private val effect: WishAnimation?,   // null = no effect
) {
    private val bold: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    private val medium: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_medium) }.getOrNull() ?: Typeface.DEFAULT
    private val photo: Bitmap? = if (showPhoto) PhotoStore.bitmap(ctx, person) else null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val headline = title.ifBlank { WishCard.headline(event) }
    private val count = WishCard.countLine(event, next)
    private val date = next?.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))

    private fun ease(x: Float): Float { val y = x.coerceIn(0f, 1f) - 1; return 1 + 2.70158f * y * y * y + 1.70158f * y * y }

    fun draw(c: Canvas, t: Float, w: Float, h: Float) {
        effect?.drawEffectOnly(c, t, w, h)
        if (!showText) return
        val k = ease((t - 0.6f) / 0.7f)
        if (k <= 0f) return
        val u = min(w, h) / 720f           // size unit
        val bandH = 210f * u
        val top = h - bandH * k
        // soft dark band at the bottom so the text is readable on any video
        p.shader = LinearGradient(0f, top - 60 * u, 0f, h, 0x00000000, 0xC0000000.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, top - 60 * u, w, h, p); p.shader = null
        var x = 40f * u
        val cy = top + bandH * 0.5f
        if (photo != null) {
            val r = 72f * u
            val cx = x + r
            val sh = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val s = 2 * r / photo.width
            sh.setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate(cx - r, cy - r) })
            p.shader = sh; c.drawCircle(cx, cy, r, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = 6f * u; p.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, cy, r, p); p.style = Paint.Style.FILL
            x = cx + r + 28f * u
        }
        val maxW = w - x - 40f * u
        fun line(s: String, y: Float, tf: Typeface, size: Float, color: Int) {
            tp.typeface = tf; tp.textSize = size * u; tp.color = color
            while (tp.measureText(s) > maxW && tp.textSize > 14f) tp.textSize -= 2f
            c.drawText(s, x, y, tp)
        }
        line("${event.type.emoji} $headline", cy - 30f * u, bold, 54f, 0xFFFFFFFF.toInt())
        line(person.name.trim(), cy + 26f * u, bold, 46f, theme.accent.toInt())
        val sub = listOfNotNull(count, date).joinToString("  ·  ")
        if (sub.isNotBlank()) line(sub, cy + 70f * u, medium, 28f, 0xE6FFFFFF.toInt())
        if (from.isNotBlank() && t > 2.5f) {
            tp.textAlign = Paint.Align.RIGHT
            tp.typeface = medium; tp.textSize = 26f * u; tp.color = 0xFFFFFFFF.toInt()
            tp.alpha = (255 * ((t - 2.5f) / 0.6f).coerceIn(0f, 1f)).toInt()
            c.drawText("With love, ${from.trim()}", w - 32f * u, 56f * u, tp)
            tp.textAlign = Paint.Align.LEFT; tp.alpha = 255
        }
    }
}

/** Puts a [VideoOverlay] on your video, keeping its sound. Everything happens on the phone. */
object VideoComposer {
    private const val MAX_W = 1280

    fun compose(v: WishVideos.Video, overlay: VideoOverlay, out: File, progress: (Float) -> Unit) {
        val r = MediaMetadataRetriever()
        r.setDataSource(v.file.absolutePath)
        val durMs = v.durationMs.coerceAtMost(30_000)
        val frameCount = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
        val srcFps = if (frameCount > 0 && v.durationMs > 0) frameCount * 1000f / v.durationMs else 30f
        val fps = srcFps.roundToInt().coerceIn(15, 30)
        val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        // Output size: same shape as the video, at most 1280 wide, multiples of 16.
        val scale = min(1f, MAX_W.toFloat() / max(v.width, v.height))
        val ow = (v.width * scale / 16).roundToInt().coerceAtLeast(1) * 16
        val oh = (v.height * scale / 16).roundToInt().coerceAtLeast(1) * 16
        val total = (durMs * fps / 1000).toInt().coerceAtLeast(1)

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, ow, oh).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        val extractor = MediaExtractor().apply { setDataSource(v.file.absolutePath) }
        var audioIndex = -1
        var audioFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { audioIndex = i; audioFormat = f; break }
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            codec.start()
            out.delete()
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var vTrack = -1; var aTrack = -1; var started = false; var written = 0
            val info = MediaCodec.BufferInfo()
            fun drain(end: Boolean) {
                var idle = 0
                while (true) {
                    val idx = codec.dequeueOutputBuffer(info, if (end) 20_000 else 0)
                    when {
                        idx == MediaCodec.INFO_TRY_AGAIN_LATER -> { if (!end || ++idle > 150) return }
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            vTrack = muxer!!.addTrack(codec.outputFormat)
                            if (audioFormat != null) aTrack = runCatching { muxer!!.addTrack(audioFormat) }.getOrDefault(-1)
                            muxer!!.start(); started = true
                        }
                        idx >= 0 -> {
                            val buf = codec.getOutputBuffer(idx)
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            if (info.size > 0 && started && buf != null) {
                                info.presentationTimeUs = written * 1_000_000L / fps; written++
                                buf.position(info.offset); buf.limit(info.offset + info.size)
                                muxer!!.writeSampleData(vTrack, buf, info)
                            }
                            codec.releaseOutputBuffer(idx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
            }
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val dst = RectF(0f, 0f, ow.toFloat(), oh.toFloat())
            var frame: Bitmap? = null
            // Frames are read in small batches in order (fast); if the phone can't do that, one by one.
            var batch: List<Bitmap> = emptyList()
            var batchStart = -1
            var batchesOk = frameCount > 0
            for (i in 0 until total) {
                val tMs = i * 1000L / fps
                var got: Bitmap? = null
                if (batchesOk) {
                    val idx = (tMs * srcFps / 1000f).toInt().coerceIn(0, frameCount - 1)
                    if (idx < batchStart || idx >= batchStart + batch.size) {
                        batch.forEach { if (it !== frame) it.recycle() }
                        val n = min(12, frameCount - idx)
                        batch = runCatching { r.getFramesAtIndex(idx, n) }.getOrElse { batchesOk = false; emptyList() }
                        batchStart = idx
                    }
                    got = batch.getOrNull(idx - batchStart)
                }
                if (got == null) got = r.getFrameAtTime(tMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
                if (got != null) frame = got
                val canvas = surface.lockHardwareCanvas()
                try {
                    canvas.drawColor(0xFF000000.toInt())
                    frame?.let { b ->
                        canvas.save()
                        // Turn the picture if it comes sideways (phone videos filmed upright).
                        val sideways = (rot == 90 || rot == 270) && ((b.width > b.height) != (ow > oh))
                        if (sideways) {
                            canvas.rotate(rot.toFloat(), ow / 2f, oh / 2f)
                            canvas.scale(oh / ow.toFloat(), ow / oh.toFloat(), ow / 2f, oh / 2f)
                        }
                        canvas.drawBitmap(b, null, dst, paint)
                        canvas.restore()
                    }
                    overlay.draw(canvas, tMs / 1000f, ow.toFloat(), oh.toFloat())
                } finally { surface.unlockCanvasAndPost(canvas) }
                drain(false)
                progress((i + 1f) / total * 0.95f)
            }
            codec.signalEndOfInputStream()
            drain(true)
            surface.release()
            // Copy the original sound as it is.
            if (aTrack >= 0 && audioIndex >= 0 && started) {
                extractor.selectTrack(audioIndex)
                val buf = ByteBuffer.allocate(1 shl 20)
                val ai = MediaCodec.BufferInfo()
                while (true) {
                    val n = extractor.readSampleData(buf, 0)
                    if (n < 0) break
                    val ts = extractor.sampleTime
                    if (ts > durMs * 1000) break
                    ai.set(0, n, ts, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer!!.writeSampleData(aTrack, buf, ai)
                    extractor.advance()
                }
            }
            check(written > total / 2) { "The video came out too short" }
            progress(1f)
        } finally {
            runCatching { codec.stop() }; runCatching { codec.release() }
            runCatching { muxer?.stop() }; runCatching { muxer?.release() }
            runCatching { extractor.release() }; runCatching { r.release() }
        }
    }
}
