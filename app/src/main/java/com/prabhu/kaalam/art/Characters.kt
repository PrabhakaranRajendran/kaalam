package com.prabhu.kaalam.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import org.json.JSONObject
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Every place that shows a character (wish videos, cards, widgets, the app) goes through here.
 *
 * A character reference is a short text:
 *   "m:CUPCAKE:<bodyColor>:<accentColor>"  a built-in character (colours 0 = its own)
 *   "c:<id>"                               one of your own characters (picture / GIF / video)
 *   "none"                                 no character
 */
object Characters {
    const val NONE = "none"

    data class Custom(val id: String, val name: String, val frames: Int, val fps: Float, val dir: File)

    sealed interface Ref {
        data class Builtin(val mascot: Mascot, val body: Int, val accent: Int) : Ref
        data class Own(val id: String) : Ref
        data object Nothing : Ref
    }

    fun builtin(m: Mascot, body: Int = 0, accent: Int = 0) = "m:${m.name}:$body:$accent"

    fun parse(ref: String?): Ref {
        val r = ref?.trim().orEmpty()
        if (r.isEmpty() || r == NONE) return if (r == NONE) Ref.Nothing else Ref.Builtin(Mascot.CUPCAKE, 0, 0)
        if (r.startsWith("c:")) return Ref.Own(r.removePrefix("c:"))
        val parts = r.removePrefix("m:").split(":")
        val m = runCatching { Mascot.valueOf(parts[0]) }.getOrDefault(Mascot.CUPCAKE)
        return Ref.Builtin(m, parts.getOrNull(1)?.toIntOrNull() ?: 0, parts.getOrNull(2)?.toIntOrNull() ?: 0)
    }

    // ---------------- your own characters ----------------

    private fun root(ctx: Context) = File(ctx.filesDir, "characters").apply { mkdirs() }

    fun list(ctx: Context): List<Custom> = (root(ctx).listFiles()?.toList() ?: emptyList())
        .filter { File(it, "meta.json").exists() }
        .sortedBy { it.lastModified() }
        .mapNotNull { d -> runCatching {
            val m = JSONObject(File(d, "meta.json").readText())
            Custom(d.name, m.optString("name", "My character"), m.getInt("frames"), m.optDouble("fps", 12.0).toFloat(), d)
        }.getOrNull() }

    fun get(ctx: Context, id: String): Custom? = list(ctx).firstOrNull { it.id == id }

    fun delete(ctx: Context, id: String) {
        File(root(ctx), id).deleteRecursively()
        cache.evictAll()
    }

    fun rename(ctx: Context, id: String, name: String) {
        val f = File(File(root(ctx), id), "meta.json")
        runCatching { f.writeText(JSONObject(f.readText()).put("name", name).toString()) }
    }

    private const val MAX_SIDE = 360
    private const val MAX_FRAMES = 48

    /**
     * Imports a picture, GIF or short video as a character. Video/GIF frames are sampled
     * (up to 4 seconds, 12 frames a second). removeBackground cuts away a plain background
     * that touches the edges (works best with plain white or single-colour backgrounds).
     */
    fun import(ctx: Context, uri: Uri, name: String, removeBackground: Boolean, progress: (Float) -> Unit = {}): Custom {
        val mime = ctx.contentResolver.getType(uri).orEmpty()
        val frames: List<Bitmap> = when {
            mime.startsWith("video/") -> videoFrames(ctx, uri, progress)
            mime == "image/gif" -> gifFrames(ctx, uri)
            else -> listOf(decodeImage(ctx, uri))
        }
        require(frames.isNotEmpty()) { "Couldn't read that file" }
        val fps = if (frames.size > 1) 12f else 1f
        var out = frames.map { scaleDown(it) }
        if (removeBackground) out = out.map { cutBackground(it) }
        out = trimTogether(out)
        val id = "c" + System.currentTimeMillis()
        val dir = File(root(ctx), id).apply { mkdirs() }
        out.forEachIndexed { i, b ->
            File(dir, "f%03d.png".format(i)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        File(dir, "meta.json").writeText(JSONObject().put("name", name).put("frames", out.size).put("fps", fps.toDouble()).toString())
        return Custom(id, name, out.size, fps, dir)
    }

    private fun decodeImage(ctx: Context, uri: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val s = MAX_SIDE * 2f / max(info.size.width, info.size.height)
            if (s < 1f) d.setTargetSize(max(1, (info.size.width * s).toInt()), max(1, (info.size.height * s).toInt()))
        }

    @Suppress("DEPRECATION")
    private fun gifFrames(ctx: Context, uri: Uri): List<Bitmap> {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return emptyList()
        val movie = Movie.decodeByteArray(bytes, 0, bytes.size) ?: return listOf(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
        val dur = if (movie.duration() > 0) min(movie.duration(), 4000) else 1000
        val n = max(1, min(MAX_FRAMES, dur * 12 / 1000))
        return (0 until n).map { i ->
            val b = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
            movie.setTime(i * dur / n)
            movie.draw(Canvas(b), 0f, 0f)
            b
        }
    }

    private fun videoFrames(ctx: Context, uri: Uri, progress: (Float) -> Unit): List<Bitmap> {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 640
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 640
            val span = min(durMs, 4000L).coerceAtLeast(100L)
            val n = max(1, min(MAX_FRAMES, (span * 12 / 1000).toInt()))
            val s = MAX_SIDE * 2f / max(w, h)
            val tw = max(2, (w * min(1f, s)).toInt()); val th = max(2, (h * min(1f, s)).toInt())
            return (0 until n).mapNotNull { i ->
                progress(i / n.toFloat())
                r.getScaledFrameAtTime(i * span * 1000 / n, MediaMetadataRetriever.OPTION_CLOSEST, tw, th)
                    ?.copy(Bitmap.Config.ARGB_8888, true)
            }
        } finally {
            runCatching { r.release() }
        }
    }

    private fun scaleDown(b: Bitmap): Bitmap {
        val s = MAX_SIDE.toFloat() / max(b.width, b.height)
        val out = if (s < 1f) Bitmap.createScaledBitmap(b, max(1, (b.width * s).roundToInt()), max(1, (b.height * s).roundToInt()), true) else b
        return if (out.config == Bitmap.Config.ARGB_8888 && out.isMutable) out else out.copy(Bitmap.Config.ARGB_8888, true)
    }

    /** Flood-fills from the edges, making pixels close to the edge colour transparent. */
    private fun cutBackground(b: Bitmap): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        val corners = intArrayOf(px[0], px[w - 1], px[(h - 1) * w], px[h * w - 1])
        val key = corners.groupBy { it and 0xF0F0F0 }.maxByOrNull { it.value.size }!!.value.first()
        val kr = (key shr 16) and 255; val kg = (key shr 8) and 255; val kb = key and 255
        fun near(c: Int): Boolean {
            val dr = ((c shr 16) and 255) - kr; val dg = ((c shr 8) and 255) - kg; val db = (c and 255) - kb
            return abs(dr) + abs(dg) + abs(db) < 70
        }
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var sp = 0
        fun push(i: Int) { if (!seen[i] && near(px[i])) { seen[i] = true; stack[sp++] = i } }
        for (x in 0 until w) { push(x); push((h - 1) * w + x) }
        for (y in 0 until h) { push(y * w); push(y * w + w - 1) }
        while (sp > 0) {
            val i = stack[--sp]
            px[i] = 0
            val x = i % w; val y = i / w
            if (x > 0) push(i - 1); if (x < w - 1) push(i + 1)
            if (y > 0) push(i - w); if (y < h - 1) push(i + w)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** Crops all frames to the same box around the visible pixels. */
    private fun trimTogether(frames: List<Bitmap>): List<Bitmap> {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var bt = -1
        for (b in frames) {
            val w = b.width; val h = b.height
            val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
            for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 16) {
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bt) bt = y
            }
        }
        if (r < 0) return frames
        return frames.map { b ->
            val rr = min(r, b.width - 1); val bb = min(bt, b.height - 1)
            Bitmap.createBitmap(b, l, t, max(1, rr - l + 1), max(1, bb - t + 1))
        }
    }

    // ---------------- drawing ----------------

    private val cache = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val customCache = HashMap<String, Custom?>()

    fun frame(c: Custom, index: Int): Bitmap? {
        val key = "${c.id}/$index"
        cache.get(key)?.let { return it }
        val b = BitmapFactory.decodeFile(File(c.dir, "f%03d.png".format(index)).absolutePath) ?: return null
        cache.put(key, b)
        return b
    }

    fun invalidate() { synchronized(customCache) { customCache.clear() }; cache.evictAll() }

    /**
     * Draws [ref] with its feet at (cx, baseY), [size] px tall, at time [t] seconds.
     * flip = face the other way (used when walking back).
     */
    fun draw(ctx: Context, c: Canvas, ref: String?, motion: Motion, t: Float, cx: Float, baseY: Float, size: Float, flip: Boolean = false) {
        when (val r = parse(ref)) {
            Ref.Nothing -> Unit
            is Ref.Builtin -> {
                if (flip) { c.save(); c.scale(-1f, 1f, cx, baseY) }
                Mascots.draw(c, r.mascot, motion, t, cx, baseY, size, r.body, r.accent)
                if (flip) c.restore()
            }
            is Ref.Own -> {
                val custom = synchronized(customCache) { customCache.getOrPut(r.id) { get(ctx, r.id) } } ?: return
                val idx = if (custom.frames <= 1) 0 else ((t * custom.fps).toInt() % custom.frames)
                val b = frame(custom, idx) ?: return
                // Simple motion on top of the clip's own movement.
                val tau = (2 * PI).toFloat()
                var dy = 0f; var rot = 0f
                when (motion) {
                    Motion.JUMP -> { val q = (t % 1.25f) / 1.25f; if (q in 0.18f..0.78f) dy = -sin((q - 0.18f) / 0.6f * PI.toFloat()) * size * 0.3f }
                    Motion.DANCE -> rot = sin(t * tau * 1.4f) * 8f
                    Motion.WALK, Motion.RUN -> dy = -abs(sin(t * tau * (if (motion == Motion.RUN) 2.7f else 1.7f))) * size * 0.03f
                    Motion.WAVE -> dy = sin(t * tau * 1.1f) * size * 0.012f
                }
                val scale = size / b.height
                val w = b.width * scale
                c.save()
                c.rotate(rot, cx, baseY)
                if (flip) c.scale(-1f, 1f, cx, baseY)
                c.drawBitmap(b, Rect(0, 0, b.width, b.height), RectF(cx - w / 2, baseY - size + dy, cx + w / 2, baseY + dy), bmpPaint)
                c.restore()
            }
        }
    }

    /** A small still picture of a character (for pickers and the widget). */
    fun thumbnail(ctx: Context, ref: String?, px: Int, t: Float = 0.4f, motion: Motion = Motion.WAVE, background: Int = 0): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        if (background != 0) c.drawColor(background)
        draw(ctx, c, ref, motion, t, px / 2f, px * 0.93f, px * 0.84f)
        return b
    }
}
