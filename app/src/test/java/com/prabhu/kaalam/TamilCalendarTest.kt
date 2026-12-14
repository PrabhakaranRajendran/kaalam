package com.prabhu.kaalam

import com.prabhu.kaalam.data.TamilCalendar
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Golden values were produced by the same rules running on the Swiss Ephemeris
 * (professional astronomy library) — all 40 star-birthday cases agreed.
 */
class TamilCalendarTest {
    data class Case(val month: Int, val star: Int, val from: String, val place: String, val second: Boolean, val expected: String?)

    private val cases = listOf(
        Case(7, 17, "2027-08-25", "Tirupur", true, "2027-11-29"),
        Case(3, 5, "2026-07-10", "Tirupur", true, "2026-08-10"),
        Case(1, 14, "2027-07-06", "Tirupur", true, "2028-06-04"),
        Case(11, 20, "2027-02-10", "Chennai", true, "2027-04-01"),
        Case(7, 20, "2027-06-26", "Chennai", true, "2027-12-02"),
        Case(1, 1, "2026-09-05", "Chennai", true, "2027-06-03"),
        Case(9, 0, "2027-08-29", "Tirupur", true, "2028-02-03"),
        Case(3, 16, "2027-05-27", "Chennai", true, "2027-08-11"),
        Case(0, 21, "2026-10-12", "Chennai", true, "2027-04-29"),
        Case(6, 17, "2026-11-19", "Chennai", false, "2027-11-02"),
        Case(3, 16, "2027-07-31", "Tirupur", true, "2027-08-11"),
        Case(1, 12, "2027-01-31", "Chennai", false, "2027-05-17"),
        Case(1, 0, "2026-02-23", "Chennai", true, "2026-06-12"),
        Case(7, 12, "2027-08-03", "Tirupur", true, "2027-11-24"),
        Case(10, 6, "2026-11-15", "Tirupur", true, "2027-02-18"),
        Case(5, 0, "2026-05-01", "Tirupur", false, "2026-09-29"),
        Case(2, 7, "2027-04-22", "Chennai", true, "2027-07-06"),
        Case(7, 5, "2026-07-15", "Chennai", true, "2026-11-27"),
        Case(11, 24, "2027-01-28", "Chennai", true, "2027-04-05"),
        Case(1, 12, "2026-01-01", "Tirupur", false, "2026-05-26"),
        Case(4, 25, "2026-01-21", "Tirupur", false, "2026-08-30"),
        Case(3, 5, "2027-09-09", "Tirupur", false, "2028-07-21"),
        Case(10, 18, "2026-05-30", "Chennai", true, "2027-03-02"),
        Case(3, 14, "2027-09-17", "Tirupur", true, "2028-07-29"),
        Case(5, 26, "2026-03-18", "Tirupur", true, "2026-09-28"),
        Case(1, 6, "2027-01-13", "Chennai", true, "2027-06-07"),
        Case(5, 19, "2027-08-25", "Tirupur", true, "2027-10-08"),
        Case(7, 26, "2026-07-07", "Chennai", false, null),
        Case(10, 4, "2027-09-18", "Tirupur", false, "2028-03-05"),
        Case(3, 23, "2027-10-07", "Chennai", true, "2028-08-07"),
        Case(8, 6, "2027-09-11", "Tirupur", false, "2027-12-16"),
        Case(1, 13, "2026-02-09", "Chennai", true, "2026-05-28"),
        Case(8, 8, "2027-02-06", "Chennai", false, "2028-01-14"),
        Case(4, 13, "2026-06-29", "Tirupur", true, "2026-09-14"),
        Case(11, 2, "2027-07-27", "Chennai", true, "2028-03-30"),
        Case(10, 19, "2026-07-28", "Chennai", true, "2027-03-03"),
        Case(11, 0, "2027-04-02", "Chennai", true, "2027-04-08"),
        Case(3, 1, "2027-01-13", "Chennai", true, "2027-07-27"),
        Case(8, 18, "2026-05-22", "Chennai", true, "2027-01-06"),
        Case(7, 10, "2026-01-19", "Chennai", true, "2026-12-02"),
    )

    @Test fun starBirthdaysMatchSwissEphemeris() {
        for (c in cases) {
            val got = TamilCalendar.nextStarBirthday(c.month, c.star, LocalDate.parse(c.from), TamilCalendar.place(c.place), c.second)
            assertEquals("month=${c.month} star=${c.star} from=${c.from} ${c.place}", c.expected, got?.toString())
        }
    }

    private val moments = listOf(
        Triple("2010-07-31T22:51", 25, 3),
        Triple("1995-08-12T09:43", 23, 3),
        Triple("1989-10-14T03:39", 25, 5),
        Triple("1954-04-13T03:55", 9, 11),
        Triple("1952-09-17T17:59", 9, 5),
        Triple("1959-07-20T12:01", 20, 3),
        Triple("2011-07-13T19:31", 18, 2),
        Triple("1958-08-02T00:51", 23, 3),
        Triple("1989-09-09T14:08", 18, 4),
        Triple("1990-09-10T00:38", 1, 4),
        Triple("1967-06-07T07:00", 2, 1),
        Triple("1959-03-30T13:53", 18, 11),
        Triple("1959-08-09T12:07", 12, 3),
        Triple("2007-10-24T13:26", 25, 6),
        Triple("2019-09-05T21:19", 16, 4),
        Triple("1996-12-04T14:22", 11, 7),
        Triple("1955-09-04T05:11", 25, 4),
        Triple("1966-07-13T05:00", 1, 2),
        Triple("1993-08-03T08:52", 22, 3),
        Triple("1994-11-22T15:46", 6, 7),
    )

    @Test fun birthStarAndSunSign() {
        for ((t, star, sign) in moments) {
            val at = LocalDateTime.parse(t)
            assertEquals("star at $t", star, TamilCalendar.starAtMoment(at))
            val jd = TamilCalendar.jd(at.toLocalDate(), at.toLocalTime().toSecondOfDay() / 3600.0)
            assertEquals("sign at $t", sign, TamilCalendar.signAt(jd))
        }
    }

    /** Real-world check: Onam = Thiruvonam star in Chingam (Aavani), Kerala. */
    @Test fun onamDates() {
        val kochi = TamilCalendar.Place("Kochi", 10.0, 76.3)
        assertEquals("2023-08-29", TamilCalendar.nextStarBirthday(4, 21, LocalDate.of(2023, 7, 1), kochi, true).toString())
        assertEquals("2024-09-15", TamilCalendar.nextStarBirthday(4, 21, LocalDate.of(2024, 7, 1), kochi, true).toString())
        assertEquals("2025-09-05", TamilCalendar.nextStarBirthday(4, 21, LocalDate.of(2025, 7, 1), kochi, true).toString())
    }

    @Test fun starChangesDuringDay() {
        val s = TamilCalendar.starsOfDay(LocalDate.of(2026, 12, 14), TamilCalendar.place("Chennai"))
        if (s.second != null) assertEquals((s.first + 1) % 27, s.second)
    }
}
