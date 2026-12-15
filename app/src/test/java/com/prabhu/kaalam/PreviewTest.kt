package com.prabhu.kaalam

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import com.prabhu.kaalam.art.Characters
import com.prabhu.kaalam.art.Effect
import com.prabhu.kaalam.art.Mascot
import com.prabhu.kaalam.art.Mascots
import com.prabhu.kaalam.art.Motion
import com.prabhu.kaalam.art.WishAnimation
import com.prabhu.kaalam.art.WishStyle
import com.prabhu.kaalam.data.AppData
import com.prabhu.kaalam.data.Event
import com.prabhu.kaalam.data.EventType
import com.prabhu.kaalam.data.Person
import com.prabhu.kaalam.data.Profile
import com.prabhu.kaalam.data.WishLogEntry
import com.prabhu.kaalam.report.Period
import com.prabhu.kaalam.report.ReportData
import com.prabhu.kaalam.report.ReportRenderer
import com.prabhu.kaalam.wish.WishCard
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Draws the artwork to PNG files (build/previews) so it can be checked without a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PreviewTest {
    private val out = File("build/previews").apply { mkdirs() }
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private val today = LocalDate.of(2026, 12, 14)
    private val people = listOf(
        Person(id = "p1", name = "Arunthathi T", relation = "Wife", group = "Family", color = 1,
            events = listOf(Event(id = "e1", date = LocalDate.of(1993, 3, 30)))),
        Person(id = "p2", name = "Amma", relation = "Mother", group = "Family", color = 0,
            events = listOf(Event(id = "e2", date = LocalDate.of(1966, 12, 20)),
                Event(id = "e2s", type = EventType.STAR, date = LocalDate.of(1966, 12, 20), starIndex = 5, tamilMonth = 8))),
        Person(id = "p3", name = "Ravi & Meena", group = "Friends", color = 2,
            events = listOf(Event(id = "e3", type = EventType.ANNIVERSARY, date = LocalDate.of(2001, 1, 8)))),
        Person(id = "p4", name = "Kavya", group = "Office", color = 3, events = listOf(Event(id = "e4", date = LocalDate.of(1995, 2, 14)))),
        Person(id = "p5", name = "Pradeep Traders", group = "Customers", color = 4,
            events = listOf(Event(id = "e5", type = EventType.CUSTOM, customName = "Shop anniversary", date = LocalDate.of(2016, 12, 25)))),
        Person(id = "p6", name = "Arjun", group = "Family", color = 5, events = listOf(Event(id = "e6", date = LocalDate.of(2015, 1, 20)))),
    )
    private val data = AppData(profile = Profile("Prabhu", LocalDate.of(1990, 1, 15)), people = people,
        wishLog = listOf(WishLogEntry("p2", "e2", LocalDate.of(2026, 12, 12), "video")))

    @Test fun mascots() {
        val w = 1000; val h = 1050
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(0xFFF4F7F8.toInt())
        Mascot.entries.forEachIndexed { i, m ->
            Motion.entries.forEachIndexed { j, mo -> Mascots.draw(c, m, mo, 0.37f + j * 0.21f, 100f + j * 190f, 180f + i * 250f, 190f) }
        }
        save(b, "1_characters")
    }

    @Test fun wishes() {
        val ctx = RuntimeEnvironment.getApplication()
        val p = people[0]; val ev = p.events[0]
        val next = LocalDate.of(2027, 3, 30)
        val styles = listOf(
            WishStyle(WishCard.Theme.TEAL, Effect.CONFETTI, Characters.builtin(Mascot.CUPCAKE), Motion.WAVE, ""),
            WishStyle(WishCard.Theme.PURPLE, Effect.BALLOONS, Characters.builtin(Mascot.ELEPHANT), Motion.DANCE, ""),
            WishStyle(WishCard.Theme.CORAL, Effect.PETALS, Characters.builtin(Mascot.GIFT), Motion.WALK, "Happy Birthday Kanna"),
        )
        styles.forEachIndexed { si, st ->
            val anim = WishAnimation(ctx, p, ev, next, st, "Prabhu")
            val times = floatArrayOf(0.6f, 1.6f, 3.5f, 6f)
            val fw = 360; val fh = 448
            val sheet = Bitmap.createBitmap(fw * times.size, fh, Bitmap.Config.ARGB_8888)
            val c = Canvas(sheet)
            times.forEachIndexed { k, t ->
                c.save(); c.translate((k * fw).toFloat(), 0f); anim.draw(c, t, fw, fh); c.restore()
            }
            save(sheet, "2_wish_${si}_${st.effect.name.lowercase()}")
        }
        save(WishCard.render(ctx, p, ev, next, WishCard.Theme.TEAL, "Prabhu", "", Characters.builtin(Mascot.BALLOON)), "3_card")
    }

    @Test fun reports() {
        val ctx = RuntimeEnvironment.getApplication()
        for (period in listOf(Period.THREE, Period.YEAR)) {
            val r = ReportRenderer(ctx, ReportData(data, period, today), 0xFF0F6E78.toInt(), 0xFF0A4E56.toInt(), "Prabhu")
            for (i in 0 until minOf(2, r.pageCount)) {
                val s = 2f
                val b = Bitmap.createBitmap((ReportRenderer.PW * s).toInt(), (ReportRenderer.PH * s).toInt(), Bitmap.Config.ARGB_8888)
                val c = Canvas(b); c.scale(s, s); r.drawPage(c, i)
                save(b, "4_report_${period.name.lowercase()}_p${i + 1}")
            }
        }
    }

    @Test fun videoOverlay() {
        val ctx = RuntimeEnvironment.getApplication()
        val p = people[0]; val ev = p.events[0]
        val next = LocalDate.of(2027, 3, 30)
        val b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val bg = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 0f, 720f, 0xFF9CC9E6.toInt(), 0xFFE8C99A.toInt(), android.graphics.Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, 1280f, 720f, bg)
        val eff = WishAnimation(ctx, p, ev, next, WishStyle(WishCard.Theme.TEAL, Effect.PETALS, Characters.NONE, Motion.WAVE, ""), "Prabhu")
        com.prabhu.kaalam.wish.VideoOverlay(ctx, p, ev, next, "", "Prabhu", WishCard.Theme.TEAL, true, true, eff).draw(c, 3.2f, 1280f, 720f)
        save(b, "7_my_video_overlay")
    }

    @Test fun widgetFrames() {
        val ctx = RuntimeEnvironment.getApplication()
        val n = 8; val px = 128
        val b = Bitmap.createBitmap(px * n, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(0xFF0F6E78.toInt())
        for (i in 0 until n) {
            c.drawBitmap(Characters.thumbnail(ctx, Characters.builtin(Mascot.ELEPHANT), px, i * 0.714f / n, Motion.DANCE), (i * px).toFloat(), 0f, null)
        }
        save(b, "5_widget_frames")
    }
}
