package com.prabhu.kaalam.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Tamil star birthday (நட்சத்திர பிறந்தநாள்).
 *
 * - Moon: Meeus "Astronomical Algorithms" ch. 47 (main 59 terms), Sun: Meeus ch. 25.
 *   Checked against the Swiss Ephemeris: Moon within 0.01°, Sun within 0.01° (1940–2060).
 * - Sidereal positions use the Lahiri (Chitrapaksha) ayanamsa.
 * - The star of a day = the star at local sunrise. The Tamil month of a day = the Sun's sign at
 *   sunset (if the Sun changes sign before sunset, that day is day 1 of the new month).
 * - If the birth star comes twice in the birth month, the second day is used (traditional rule),
 *   unless "first" is chosen in settings.
 * All times are Indian Standard Time.
 */
object TamilCalendar {
    data class Place(val name: String, val lat: Double, val lon: Double)

    val places = listOf(
        Place("Chennai", 13.0827, 80.2707), Place("Tirupur", 11.1085, 77.3411), Place("Coimbatore", 11.0168, 76.9558),
        Place("Madurai", 9.9252, 78.1198), Place("Tiruchirappalli", 10.7905, 78.7047), Place("Salem", 11.6643, 78.1460),
        Place("Erode", 11.3410, 77.7172), Place("Tirunelveli", 8.7139, 77.7567), Place("Thanjavur", 10.7870, 79.1378),
        Place("Vellore", 12.9165, 79.1325), Place("Puducherry", 11.9416, 79.8083), Place("Kanyakumari", 8.0883, 77.5385),
        Place("Hosur", 12.7409, 77.8253), Place("Bengaluru", 12.9716, 77.5946),
    )

    fun place(name: String?): Place = places.firstOrNull { it.name.equals(name, true) } ?: places.first()

    val starsTa = listOf(
        "அஸ்வினி", "பரணி", "கார்த்திகை", "ரோகிணி", "மிருகசீரிடம்", "திருவாதிரை", "புனர்பூசம்", "பூசம்", "ஆயில்யம்",
        "மகம்", "பூரம்", "உத்திரம்", "அஸ்தம்", "சித்திரை", "சுவாதி", "விசாகம்", "அனுஷம்", "கேட்டை",
        "மூலம்", "பூராடம்", "உத்திராடம்", "திருவோணம்", "அவிட்டம்", "சதயம்", "பூரட்டாதி", "உத்திரட்டாதி", "ரேவதி",
    )
    val starsEn = listOf(
        "Ashwini", "Bharani", "Karthigai", "Rohini", "Mirugasirisham", "Thiruvathirai", "Punarpoosam", "Poosam", "Ayilyam",
        "Magam", "Pooram", "Uthiram", "Hastham", "Chithirai", "Swathi", "Visakam", "Anusham", "Kettai",
        "Moolam", "Pooradam", "Uthiradam", "Thiruvonam", "Avittam", "Sadhayam", "Poorattathi", "Uthirattathi", "Revathi",
    )
    val monthsTa = listOf("சித்திரை", "வைகாசி", "ஆனி", "ஆடி", "ஆவணி", "புரட்டாசி", "ஐப்பசி", "கார்த்திகை", "மார்கழி", "தை", "மாசி", "பங்குனி")
    val monthsEn = listOf("Chithirai", "Vaikasi", "Aani", "Aadi", "Aavani", "Purattasi", "Aippasi", "Karthigai", "Margazhi", "Thai", "Maasi", "Panguni")

    fun starName(i: Int) = if (i in 0..26) "${starsEn[i]} (${starsTa[i]})" else "—"
    fun monthName(i: Int) = if (i in 0..11) "${monthsEn[i]} (${monthsTa[i]})" else "—"

    // ---------------- astronomy ----------------

    private const val R = PI / 180.0
    private const val IST = 5.5 / 24.0

    /** Julian day (UT) of a local IST date + hours. */
    fun jd(date: LocalDate, istHours: Double): Double = date.toEpochDay() + 2440587.5 + istHours / 24.0 - IST

    private fun norm(x: Double): Double { val r = x % 360.0; return if (r < 0) r + 360.0 else r }

    // (D, M, M', F, coefficient in 1e-6 degrees)
    private val moonTerms = arrayOf(
        intArrayOf(0, 0, 1, 0, 6288774), intArrayOf(2, 0, -1, 0, 1274027), intArrayOf(2, 0, 0, 0, 658314),
        intArrayOf(0, 0, 2, 0, 213618), intArrayOf(0, 1, 0, 0, -185116), intArrayOf(0, 0, 0, 2, -114332),
        intArrayOf(2, 0, -2, 0, 58793), intArrayOf(2, -1, -1, 0, 57066), intArrayOf(2, 0, 1, 0, 53322),
        intArrayOf(2, -1, 0, 0, 45758), intArrayOf(0, 1, -1, 0, -40923), intArrayOf(1, 0, 0, 0, -34720),
        intArrayOf(0, 1, 1, 0, -30383), intArrayOf(2, 0, 0, -2, 15327), intArrayOf(0, 0, 1, 2, -12528),
        intArrayOf(0, 0, 1, -2, 10980), intArrayOf(4, 0, -1, 0, 10675), intArrayOf(0, 0, 3, 0, 10034),
        intArrayOf(4, 0, -2, 0, 8548), intArrayOf(2, 1, -1, 0, -7888), intArrayOf(2, 1, 0, 0, -6766),
        intArrayOf(1, 0, -1, 0, -5163), intArrayOf(1, 1, 0, 0, 4987), intArrayOf(2, -1, 1, 0, 4036),
        intArrayOf(2, 0, 2, 0, 3994), intArrayOf(4, 0, 0, 0, 3861), intArrayOf(2, 0, -3, 0, 3665),
        intArrayOf(0, 1, -2, 0, -2689), intArrayOf(2, 0, -1, 2, -2602), intArrayOf(2, -1, -2, 0, 2390),
        intArrayOf(1, 0, 1, 0, -2348), intArrayOf(2, -2, 0, 0, 2236), intArrayOf(0, 1, 2, 0, -2120),
        intArrayOf(0, 2, 0, 0, -2069), intArrayOf(2, -2, -1, 0, 2048), intArrayOf(2, 0, 1, -2, -1773),
        intArrayOf(2, 0, 0, 2, -1595), intArrayOf(4, -1, -1, 0, 1215), intArrayOf(0, 0, 2, 2, -1110),
        intArrayOf(3, 0, -1, 0, -892), intArrayOf(2, 1, 1, 0, -810), intArrayOf(4, -1, -2, 0, 759),
        intArrayOf(0, 2, -1, 0, -713), intArrayOf(2, 2, -1, 0, -700), intArrayOf(2, 1, -2, 0, 691),
        intArrayOf(2, -1, 0, -2, 596), intArrayOf(4, 0, 1, 0, 549), intArrayOf(0, 0, 4, 0, 537),
        intArrayOf(4, -1, 0, 0, 520), intArrayOf(1, 0, -2, 0, -487), intArrayOf(2, 1, 0, -2, -399),
        intArrayOf(0, 0, 2, -2, -381), intArrayOf(1, 1, 1, 0, 351), intArrayOf(3, 0, -2, 0, -340),
        intArrayOf(4, 0, -3, 0, 330), intArrayOf(2, -1, 2, 0, 327), intArrayOf(0, 2, 1, 0, -323),
        intArrayOf(1, 1, -1, 0, 299), intArrayOf(2, 0, 3, 0, 294),
    )

    /** Moon's tropical (apparent) longitude, degrees. jd = Julian day UT. */
    fun moonLongitude(jd: Double): Double {
        val t = (jd + 69.0 / 86400.0 - 2451545.0) / 36525.0
        val t2 = t * t; val t3 = t2 * t; val t4 = t3 * t
        val lp = 218.3164477 + 481267.88123421 * t - 0.0015786 * t2 + t3 / 538841.0 - t4 / 65194000.0
        val d = 297.8501921 + 445267.1114034 * t - 0.0018819 * t2 + t3 / 545868.0 - t4 / 113065000.0
        val m = 357.5291092 + 35999.0502909 * t - 0.0001536 * t2 + t3 / 24490000.0
        val mp = 134.9633964 + 477198.8675055 * t + 0.0087414 * t2 + t3 / 69699.0 - t4 / 14712000.0
        val f = 93.2720950 + 483202.0175233 * t - 0.0036539 * t2 - t3 / 3526000.0 + t4 / 863310000.0
        val a1 = 119.75 + 131.849 * t
        val a2 = 53.09 + 479264.290 * t
        val e = 1 - 0.002516 * t - 0.0000074 * t2
        var s = 0.0
        for (k in moonTerms) {
            var term = k[4] * sin((k[0] * d + k[1] * m + k[2] * mp + k[3] * f) * R)
            when (abs(k[1])) { 1 -> term *= e; 2 -> term *= e * e }
            s += term
        }
        s += 3958 * sin(a1 * R) + 1962 * sin((lp - f) * R) + 318 * sin(a2 * R)
        val om = 125.04452 - 1934.136261 * t
        val nut = -0.004778 * sin(om * R) - 0.000367 * sin(2 * (280.4665 + 36000.7698 * t) * R)
        return norm(lp + s / 1e6 + nut)
    }

    /** Sun's tropical (apparent) longitude, degrees. */
    fun sunLongitude(jd: Double): Double {
        val t = (jd + 69.0 / 86400.0 - 2451545.0) / 36525.0
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val m = 357.52911 + 35999.05029 * t - 0.0001537 * t * t
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(m * R) +
            (0.019993 - 0.000101 * t) * sin(2 * m * R) + 0.000289 * sin(3 * m * R)
        val om = 125.04 - 1934.136 * t
        return norm(l0 + c - 0.00569 - 0.00478 * sin(om * R))
    }

    /** Lahiri ayanamsa, degrees. */
    fun ayanamsa(jd: Double): Double = 23.8571 + (jd - 2451545.0) / 365.25 * 50.2788 / 3600.0

    fun starAt(jd: Double): Int = floor(norm(moonLongitude(jd) - ayanamsa(jd)) / (360.0 / 27.0)).toInt().coerceIn(0, 26)
    fun signAt(jd: Double): Int = floor(norm(sunLongitude(jd) - ayanamsa(jd)) / 30.0).toInt().coerceIn(0, 11)

    /** Sunrise and sunset in IST hours (NOAA method). */
    fun sunriseSunset(date: LocalDate, p: Place): Pair<Double, Double> {
        val jdNoon = jd(date, 12.0 + 5.5)
        val t = (jdNoon - 2451545.0) / 36525.0
        val l0 = norm(280.46646 + t * (36000.76983 + 0.0003032 * t))
        val m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val c = sin(m * R) * (1.914602 - t * (0.004817 + 0.000014 * t)) + sin(2 * m * R) * (0.019993 - 0.000101 * t) + sin(3 * m * R) * 0.000289
        val om = 125.04 - 1934.136 * t
        val lam = l0 + c - 0.00569 - 0.00478 * sin(om * R)
        val eps0 = 23 + (26 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60) / 60
        val eps = eps0 + 0.00256 * cos(om * R)
        val dec = asin(sin(eps * R) * sin(lam * R))
        val y = tan(eps * R / 2).let { it * it }
        val eqt = 4 / R * (y * sin(2 * l0 * R) - 2 * e * sin(m * R) + 4 * e * y * sin(m * R) * cos(2 * l0 * R) -
            0.5 * y * y * sin(4 * l0 * R) - 1.25 * e * e * sin(2 * m * R))
        val cosHa = cos(90.833 * R) / (cos(p.lat * R) * cos(dec)) - tan(p.lat * R) * tan(dec)
        val ha = acos(cosHa.coerceIn(-1.0, 1.0)) / R
        val noonUtcMin = 720 - 4 * p.lon - eqt
        val rise = (noonUtcMin - 4 * ha) / 60.0 + 5.5
        val set = (noonUtcMin + 4 * ha) / 60.0 + 5.5
        return rise to set
    }

    data class DayInfo(val star: Int, val month: Int)

    private val dayCache = object : LinkedHashMap<String, DayInfo>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DayInfo>?) = size > 3000
    }

    /** Star at sunrise and Tamil month (sign at sunset) of a civil day. */
    fun dayInfo(date: LocalDate, p: Place): DayInfo = synchronized(dayCache) {
        dayCache.getOrPut("${p.name}|$date") {
            val (rise, set) = sunriseSunset(date, p)
            DayInfo(starAt(jd(date, rise)), signAt(jd(date, set)))
        }
    }

    /** Birth star at an exact moment (IST). */
    fun starAtMoment(at: LocalDateTime): Int =
        starAt(jd(at.toLocalDate(), at.toLocalTime().toSecondOfDay() / 3600.0))

    /** The Tamil month of a civil day. */
    fun monthOf(date: LocalDate, p: Place): Int = dayInfo(date, p).month

    /**
     * When the date of birth is known but not the time: the star(s) during that day (sunrise to
     * next sunrise) and, if it changes, the IST time of the change.
     */
    data class StarsOfDay(val first: Int, val second: Int?, val changeAt: LocalTime?)

    fun starsOfDay(date: LocalDate, p: Place): StarsOfDay {
        val (rise, _) = sunriseSunset(date, p)
        val start = jd(date, rise)
        val end = jd(date.plusDays(1), sunriseSunset(date.plusDays(1), p).first)
        val a = starAt(start)
        val b = starAt(end)
        if (a == b) return StarsOfDay(a, null, null)
        var lo = start; var hi = end
        repeat(40) { val mid = (lo + hi) / 2; if (starAt(mid) == a) lo = mid else hi = mid }
        val istDays = hi + IST - 2440587.5
        val secs = ((istDays - floor(istDays)) * 86400).toInt().coerceIn(0, 86399)
        return StarsOfDay(a, (a + 1) % 27, LocalTime.ofSecondOfDay(secs.toLong()))
    }

    private val nextCache = object : LinkedHashMap<String, LocalDate?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LocalDate?>?) = size > 400
    }

    /**
     * The next star birthday on or after [from]: the day in Tamil month [month] whose sunrise star is [star].
     * secondIfTwice: when the star occurs twice in that month, take the second (traditional) or the first.
     */
    fun nextStarBirthday(month: Int, star: Int, from: LocalDate, p: Place, secondIfTwice: Boolean = true): LocalDate? {
        if (month !in 0..11 || star !in 0..26) return null
        val key = "$month|$star|$from|${p.name}|$secondIfTwice"
        synchronized(nextCache) { if (nextCache.containsKey(key)) return nextCache[key] }
        // Start scanning from the beginning of the month run that contains `from` (so "today" still counts),
        // looking ~13 months ahead.
        var start = from
        var guard = 0
        while (dayInfo(start.minusDays(1), p).month == month && guard < 40) { start = start.minusDays(1); guard++ }
        var result: LocalDate? = null
        var run = mutableListOf<LocalDate>()
        var d = start
        val end = from.plusDays(400)
        while (!d.isAfter(end)) {
            val info = dayInfo(d, p)
            if (info.month == month) {
                if (info.star == star) run.add(d)
            } else if (run.isNotEmpty()) {
                val pick = if (secondIfTwice) run.last() else run.first()
                if (!pick.isBefore(from)) { result = pick; break }
                run = mutableListOf()
            }
            d = d.plusDays(1)
        }
        if (result == null && run.isNotEmpty()) {
            val pick = if (secondIfTwice) run.last() else run.first()
            if (!pick.isBefore(from)) result = pick
        }
        synchronized(nextCache) { nextCache[key] = result }
        return result
    }
}
