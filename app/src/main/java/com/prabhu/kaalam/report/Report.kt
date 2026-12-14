package com.prabhu.kaalam.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import com.prabhu.kaalam.R
import com.prabhu.kaalam.data.AppData
import com.prabhu.kaalam.data.DateMath
import com.prabhu.kaalam.data.Event
import com.prabhu.kaalam.data.EventType
import com.prabhu.kaalam.data.Person
import com.prabhu.kaalam.data.Texts
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class Period(val label: String, val months: Int) {
    MONTH("This month", 1), THREE("3 months", 3), SIX("6 months", 6), YEAR("12 months", 12),
}

/** Everything a report shows, worked out once. */
class ReportData(val data: AppData, val period: Period, val today: LocalDate = LocalDate.now()) {
    data class Item(val person: Person, val event: Event, val date: LocalDate, val count: Int?, val wished: Boolean)

    val start: LocalDate = today.withDayOfMonth(1)
    val end: LocalDate = YearMonth.from(start).plusMonths(period.months - 1L).atEndOfMonth()

    val items: List<Item> = data.people.flatMap { p ->
        p.events.mapNotNull { ev ->
            val d = DateMath.next(ev, start) ?: return@mapNotNull null
            if (d.isAfter(end)) return@mapNotNull null
            val count = if (ev.yearKnown && (ev.yearly || ev.type == EventType.STAR)) (d.year - ev.date.year).takeIf { it > 0 } else null
            val wished = data.wishLog.any { it.eventId == ev.id && !it.date.isBefore(d.minusDays(3)) && !it.date.isAfter(d.plusDays(3)) }
            Item(p, ev, d, count, wished)
        }
    }.sortedWith(compareBy({ it.date }, { it.person.name.lowercase() }))

    fun countOf(t: EventType) = items.count { it.event.type == t }
    fun totalOf(t: EventType) = data.people.sumOf { p -> p.events.count { it.type == t } }

    val pastItems = items.filter { !it.date.isAfter(today) }
    val wishedCount = pastItems.count { it.wished }

    val byGroup: List<Pair<String, Int>> = items.groupBy { it.person.group.ifBlank { "No group" } }
        .map { it.key to it.value.size }.sortedByDescending { it.second }

    /** Buckets for the bar chart: weeks for one month, months otherwise. Each = counts per type. */
    val buckets: List<Pair<String, IntArray>> = if (period == Period.MONTH) {
        (0 until 5).map { w ->
            val from = start.plusDays(w * 7L); val to = min(start.plusDays(w * 7L + 6).toEpochDay(), end.toEpochDay())
            val arr = IntArray(4)
            items.filter { it.date.toEpochDay() in from.toEpochDay()..to }.forEach { arr[it.event.type.ordinal]++ }
            "Week ${w + 1}" to arr
        }.filter { (label, _) -> label.isNotEmpty() }
    } else {
        (0 until period.months).map { m ->
            val ym = YearMonth.from(start).plusMonths(m.toLong())
            val arr = IntArray(4)
            items.filter { YearMonth.from(it.date) == ym }.forEach { arr[it.event.type.ordinal]++ }
            ym.atDay(1).format(DateTimeFormatter.ofPattern(if (period == Period.YEAR) "MMM" else "MMM yy", Locale.ENGLISH)) to arr
        }
    }

    /** Special ages: 1, 18, 21, 25, 50, 60 (Shashtiabdapoorthi), 75, 80 (Sathabhishekam), 100, every 10th; anniversaries 1, 5, 10, 25, 40, 50, 60. */
    val milestones: List<Pair<Item, String>> = items.mapNotNull { it ->
        val n = it.count ?: return@mapNotNull null
        val note = when (it.event.type) {
            EventType.BIRTHDAY, EventType.STAR -> when {
                n == 60 -> "60th — Shashtiabdapoorthi"
                n == 80 -> "80th — Sathabhishekam"
                n == 1 -> "First birthday"
                n == 18 -> "Turning 18"
                n in listOf(21, 25, 50, 75, 100) || n % 10 == 0 -> "Turning $n"
                else -> null
            }
            EventType.ANNIVERSARY -> when (n) {
                1 -> "1st anniversary"
                5, 10, 40, 60 -> "${DateMath.ordinal(n)} anniversary"
                25 -> "25th — Silver jubilee"
                50 -> "50th — Golden jubilee"
                else -> null
            }
            EventType.CUSTOM -> if (n % 5 == 0) "${DateMath.ordinal(n)} ${Texts.eventLabel(it.event)}" else null
        }
        note?.let { x -> it to x }
    }

    val rangeText: String = if (period == Period.MONTH) start.format(Texts.monthYear)
    else "${start.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH))} – ${end.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH))}"
}

/**
 * Draws report pages (A4, 595 × 842 points) — the same drawing is shown in the app and saved as PDF.
 */
class ReportRenderer(ctx: Context, private val r: ReportData, private val primary: Int, private val dark: Int, private val author: String) {
    companion object {
        const val PW = 595f
        const val PH = 842f
        private const val ROWS_PER_PAGE = 30
    }

    private val bold: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    private val medium: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_medium) }.getOrNull() ?: Typeface.DEFAULT
    private val regular: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.poppins_regular) }.getOrNull() ?: Typeface.DEFAULT
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()

    private val ink = 0xFF14232A.toInt()
    private val muted = 0xFF6B8287.toInt()
    private val line = 0xFFE3EAEC.toInt()
    private val panel = 0xFFF3F6F9.toInt()
    private val typeColors = intArrayOf(0xFFFF7A59.toInt(), 0xFF8B5CF6.toInt(), 0xFFF5A524.toInt(), 0xFFE0457B.toInt())
    private val typeTints = intArrayOf(0xFFFFE9E2.toInt(), 0xFFEFE9FE.toInt(), 0xFFFEF3DC.toInt(), 0xFFFDE4EE.toInt())
    private val groupColors = intArrayOf(primary, 0xFFF5A524.toInt(), 0xFF8B5CF6.toInt(), 0xFFE0457B.toInt(), 0xFF3B82F6.toInt(), 0xFF10B981.toInt(), 0xFF9AB0B4.toInt())

    private val listPages = max(1, (r.items.size + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE)
    val pageCount = 1 + listPages

    private fun text(c: Canvas, s: String, x: Float, y: Float, tf: Typeface, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f) {
        t.typeface = tf; t.textSize = size; t.color = color; t.textAlign = align
        var str = s
        if (maxW > 0) while (t.measureText(str) > maxW && str.length > 2) str = str.dropLast(2) + "…"
        c.drawText(str, x, y, t)
    }

    private fun card(c: Canvas, l: Float, top: Float, rgt: Float, b: Float, color: Int = panel) {
        p.style = Paint.Style.FILL; p.color = color
        rect.set(l, top, rgt, b); c.drawRoundRect(rect, 10f, 10f, p)
    }

    @Synchronized
    fun drawPage(c: Canvas, index: Int) {
        p.style = Paint.Style.FILL; p.color = 0xFFFFFFFF.toInt(); c.drawRect(0f, 0f, PW, PH, p)
        header(c)
        if (index == 0) overview(c) else list(c, index - 1)
        text(c, "Kaalam · ${author.ifBlank { "Report" }} · page ${index + 1} of $pageCount", 36f, PH - 22f, regular, 7.5f, muted)
        text(c, "Generated ${r.today.format(Texts.dMMMyyyy)}", PW - 36f, PH - 22f, regular, 7.5f, muted, Paint.Align.RIGHT)
    }

    private fun header(c: Canvas) {
        p.style = Paint.Style.FILL; p.color = primary
        path.reset(); path.addRoundRect(RectF(24f, 24f, PW - 24f, 92f), floatArrayOf(14f, 14f, 14f, 14f, 0f, 0f, 0f, 0f), Path.Direction.CW)
        c.drawPath(path, p)
        text(c, "Kaalam", 44f, 54f, bold, 20f, 0xFFFFFFFF.toInt())
        text(c, "Events report · ${r.rangeText}", 44f, 75f, regular, 10f, 0xE6FFFFFF.toInt())
        text(c, r.today.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)), PW - 44f, 54f, bold, 10f, 0xFFFFFFFF.toInt(), Paint.Align.RIGHT)
        if (author.isNotBlank()) text(c, author, PW - 44f, 74f, regular, 9f, 0xCCFFFFFF.toInt(), Paint.Align.RIGHT)
    }

    private fun ring(c: Canvas, cx: Float, cy: Float, value: Int, total: Int, label: String, color: Int, tint: Int, unit: String) {
        val rad = 30f
        p.style = Paint.Style.STROKE; p.strokeWidth = 8f; p.strokeCap = Paint.Cap.ROUND
        p.color = tint; c.drawCircle(cx, cy, rad, p)
        val frac = if (total > 0) min(1f, value / total.toFloat()) else 0f
        if (frac > 0) { p.color = color; rect.set(cx - rad, cy - rad, cx + rad, cy + rad); c.drawArc(rect, -90f, 360f * frac, false, p) }
        p.style = Paint.Style.FILL
        text(c, value.toString(), cx, cy + 2f, bold, 15f, ink, Paint.Align.CENTER)
        text(c, "of $total", cx, cy + 13f, regular, 7f, muted, Paint.Align.CENTER)
        text(c, label, cx, cy + rad + 20f, bold, 9f, ink, Paint.Align.CENTER)
        val pct = if (total > 0) (100 * value / total) else 0
        text(c, "$pct% · $unit", cx, cy + rad + 31f, regular, 7.5f, color, Paint.Align.CENTER)
    }

    private fun overview(c: Canvas) {
        var y = 92f
        card(c, 24f, y, PW - 24f, 250f, 0xFFFFFFFF.toInt())
        text(c, "This period at a glance", 44f, y + 26f, bold, 11f, ink)
        val cy = y + 82f
        val xs = floatArrayOf(110f, 235f, 360f, 485f)
        ring(c, xs[0], cy, r.countOf(EventType.BIRTHDAY), r.totalOf(EventType.BIRTHDAY), "Birthdays", typeColors[0], typeTints[0], "of all")
        ring(c, xs[1], cy, r.countOf(EventType.ANNIVERSARY), r.totalOf(EventType.ANNIVERSARY), "Anniversaries", typeColors[1], typeTints[1], "of all")
        ring(c, xs[2], cy, r.countOf(EventType.STAR), max(r.totalOf(EventType.STAR), r.countOf(EventType.STAR)), "Star birthdays", typeColors[3], typeTints[3], "of all")
        ring(c, xs[3], cy, r.wishedCount, r.pastItems.size, "Wished", 0xFF1E9E57.toInt(), 0xFFDFF6E8.toInt(), "so far")

        // By group (donut) + by type (bars)
        y = 262f
        card(c, 36f, y, 290f, y + 150f)
        card(c, 305f, y, PW - 36f, y + 150f)
        text(c, "By group", 50f, y + 22f, bold, 10f, ink)
        donut(c, 100f, y + 92f, 46f)
        var ly = y + 52f
        val total = r.items.size
        r.byGroup.take(6).forEachIndexed { i, (g, n) ->
            p.color = groupColors[i % groupColors.size]; c.drawCircle(166f, ly - 3f, 4f, p)
            text(c, g, 176f, ly, medium, 9f, ink, maxW = 70f)
            text(c, "$n · ${if (total > 0) 100 * n / total else 0}%", 280f, ly, regular, 8f, muted, Paint.Align.RIGHT)
            ly += 17f
        }
        if (r.byGroup.isEmpty()) text(c, "Nothing in this period", 166f, ly, regular, 9f, muted)

        text(c, "By type", 319f, y + 22f, bold, 10f, ink)
        val maxN = max(1, EventType.entries.maxOf { r.countOf(it) })
        EventType.entries.forEachIndexed { i, tpe ->
            val by = y + 50f + i * 26f
            text(c, tpe.label, 319f, by + 4f, regular, 9f, ink)
            val bx = 400f; val bw = PW - 36f - 40f - bx
            p.color = line; rect.set(bx, by - 5f, bx + bw, by + 5f); c.drawRoundRect(rect, 5f, 5f, p)
            val n = r.countOf(tpe)
            if (n > 0) { p.color = typeColors[i]; rect.set(bx, by - 5f, bx + bw * n / maxN, by + 5f); c.drawRoundRect(rect, 5f, 5f, p) }
            text(c, n.toString(), PW - 50f, by + 4f, bold, 9f, ink, Paint.Align.RIGHT)
        }

        // Month / week bars
        y = 424f
        card(c, 36f, y, PW - 36f, y + 180f)
        text(c, if (r.period == Period.MONTH) "Week by week" else "Month by month", 50f, y + 22f, bold, 10f, ink)
        var lx = PW - 50f
        listOf("custom" to 2, "star" to 3, "anniv." to 1, "birthday" to 0).forEach { (lbl, i) ->
            text(c, lbl, lx, y + 22f, regular, 7.5f, muted, Paint.Align.RIGHT)
            lx -= t.measureText(lbl) + 6f
            p.color = typeColors[i]; rect.set(lx - 7f, y + 15f, lx, y + 22f); c.drawRoundRect(rect, 2f, 2f, p)
            lx -= 14f
        }
        val chartL = 60f; val chartR = PW - 52f; val chartB = y + 150f; val chartT = y + 42f
        p.color = line; p.strokeWidth = 0.7f
        for (k in 0..3) { val gy = chartB - (chartB - chartT) * k / 3f; c.drawLine(chartL, gy, chartR, gy, p) }
        val bMax = max(1, r.buckets.maxOfOrNull { it.second.sum() } ?: 1)
        val slot = (chartR - chartL) / max(1, r.buckets.size)
        val bw = min(26f, slot * 0.55f)
        r.buckets.forEachIndexed { i, (label, arr) ->
            val cx = chartL + slot * (i + 0.5f)
            var top = chartB
            for (k in arr.indices) {
                if (arr[k] == 0) continue
                val h = (chartB - chartT) * arr[k] / bMax
                p.color = typeColors[k]; rect.set(cx - bw / 2, top - h, cx + bw / 2, top); c.drawRoundRect(rect, 3f, 3f, p)
                top -= h
            }
            if (arr.sum() > 0) text(c, arr.sum().toString(), cx, top - 4f, bold, 8f, ink, Paint.Align.CENTER)
            text(c, label, cx, chartB + 13f, regular, 7.5f, muted, Paint.Align.CENTER)
        }

        // Milestones + next up
        y = 616f
        card(c, 36f, y, 290f, PH - 46f)
        card(c, 305f, y, PW - 36f, PH - 46f)
        text(c, "Special milestones", 50f, y + 22f, bold, 10f, ink)
        if (r.milestones.isEmpty()) text(c, "None in this period", 50f, y + 44f, regular, 9f, muted)
        r.milestones.take(7).forEachIndexed { i, (it, note) ->
            val ry = y + 44f + i * 20f
            text(c, "${it.event.type.emoji} ${it.person.name}", 50f, ry, medium, 9f, ink, maxW = 120f)
            text(c, note, 50f, ry + 9f, regular, 7.5f, typeColors[it.event.type.ordinal], maxW = 150f)
            text(c, it.date.format(Texts.dMMM), 278f, ry, regular, 8f, muted, Paint.Align.RIGHT)
        }
        text(c, "Coming up next", 319f, y + 22f, bold, 10f, ink)
        val upcoming = r.items.filter { !it.date.isBefore(r.today) }.take(7)
        if (upcoming.isEmpty()) text(c, "Nothing left in this period", 319f, y + 44f, regular, 9f, muted)
        upcoming.forEachIndexed { i, it ->
            val ry = y + 44f + i * 20f
            val days = ChronoUnit.DAYS.between(r.today, it.date)
            text(c, "${it.event.type.emoji} ${it.person.name}", 319f, ry, medium, 9f, ink, maxW = 150f)
            text(c, Texts.eventLabel(it.event) + (it.count?.let { n -> " · ${DateMath.ordinal(n)}" } ?: ""), 319f, ry + 9f, regular, 7.5f, muted, maxW = 150f)
            text(c, if (days == 0L) "Today" else "in $days d", PW - 50f, ry, bold, 8.5f, primary, Paint.Align.RIGHT)
        }
    }

    private fun donut(c: Canvas, cx: Float, cy: Float, rad: Float) {
        val total = r.items.size
        p.style = Paint.Style.STROKE; p.strokeWidth = 16f; p.strokeCap = Paint.Cap.BUTT
        rect.set(cx - rad, cy - rad, cx + rad, cy + rad)
        if (total == 0) { p.color = line; c.drawCircle(cx, cy, rad, p) }
        var a = -90f
        r.byGroup.forEachIndexed { i, (_, n) ->
            val sweep = 360f * n / total
            p.color = groupColors[i % groupColors.size]; c.drawArc(rect, a, sweep, false, p); a += sweep
        }
        p.style = Paint.Style.FILL
        text(c, total.toString(), cx, cy + 3f, bold, 16f, ink, Paint.Align.CENTER)
        text(c, "events", cx, cy + 14f, regular, 7.5f, muted, Paint.Align.CENTER)
    }

    private fun list(c: Canvas, listPage: Int) {
        var y = 116f
        text(c, "Full list" + if (listPages > 1) " (${listPage + 1}/$listPages)" else "", 36f, y, bold, 12f, ink)
        y += 18f
        val cols = floatArrayOf(36f, 100f, 250f, 380f, 450f, PW - 40f)
        p.color = panel; rect.set(30f, y - 12f, PW - 30f, y + 6f); c.drawRoundRect(rect, 6f, 6f, p)
        listOf("Date", "Name", "Event", "Age / year", "Group").forEachIndexed { i, h -> text(c, h, cols[i], y, bold, 8f, muted) }
        text(c, "Wished", cols[5], y, bold, 8f, muted, Paint.Align.RIGHT)
        y += 20f
        val rows = r.items.drop(listPage * ROWS_PER_PAGE).take(ROWS_PER_PAGE)
        if (rows.isEmpty()) text(c, "Nothing in this period.", 36f, y, regular, 10f, muted)
        var lastMonth: YearMonth? = null
        rows.forEach { it ->
            val ym = YearMonth.from(it.date)
            if (ym != lastMonth) {
                text(c, it.date.format(Texts.monthYear), 36f, y, bold, 8.5f, primary); y += 14f; lastMonth = ym
            }
            val i = it.event.type.ordinal
            p.color = typeTints[i]; rect.set(30f, y - 10f, PW - 30f, y + 5f); c.drawRoundRect(rect, 4f, 4f, p)
            text(c, it.date.format(DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)), cols[0], y, medium, 8.5f, ink)
            text(c, it.person.name, cols[1], y, medium, 8.5f, ink, maxW = 140f)
            text(c, "${it.event.type.emoji} ${Texts.eventLabel(it.event)}", cols[2], y, regular, 8.5f, ink, maxW = 120f)
            text(c, it.count?.let { n -> if (it.event.type == EventType.BIRTHDAY) "turns $n" else DateMath.ordinal(n) } ?: "—", cols[3], y, regular, 8.5f, ink)
            text(c, it.person.group.ifBlank { "—" }, cols[4], y, regular, 8.5f, muted, maxW = 80f)
            text(c, if (it.wished) "✓" else "", cols[5], y, bold, 9f, 0xFF1E9E57.toInt(), Paint.Align.RIGHT)
            y += 19f
        }
    }

    /** Writes all pages to a PDF file. */
    @Synchronized
    fun writePdf(out: File) {
        val doc = PdfDocument()
        try {
            for (i in 0 until pageCount) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(PW.toInt(), PH.toInt(), i + 1).create())
                drawPage(page.canvas, i)
                doc.finishPage(page)
            }
            out.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
    }
}
