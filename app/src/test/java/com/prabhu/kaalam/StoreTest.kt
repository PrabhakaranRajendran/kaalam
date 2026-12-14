package com.prabhu.kaalam

import com.prabhu.kaalam.data.AppData
import com.prabhu.kaalam.data.DEFAULT_GROUPS
import com.prabhu.kaalam.data.DateMath
import com.prabhu.kaalam.data.Event
import com.prabhu.kaalam.data.EventType
import com.prabhu.kaalam.data.Person
import com.prabhu.kaalam.data.Profile
import com.prabhu.kaalam.data.Store
import com.prabhu.kaalam.data.WishLogEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Old data must always load completely in the new version. */
class StoreTest {
    /** Exactly what Kaalam 1.1.0 wrote. */
    private val v11 = """
        {"format":1,"updatedAt":1764000000000,
         "profile":{"name":"Prabhu","dob":"1990-01-15"},
         "customTypes":["Graduation day","Puja","Shop anniversary"],
         "pendingCalendarDeletes":["abc"],
         "wishDefaults":{"birthday":"Happy Birthday {name}!"},
         "people":[
           {"id":"p1","name":"Arunthathi T","relation":"Wife","phone":"9876543210","color":1,"notes":"likes jasmine","photo":1764000000001,
            "events":[{"id":"e1","type":"birthday","customName":"","date":"1993-03-30","yearKnown":true,"yearly":true,
                       "remindDays":[0,1],"syncCalendar":true,"showCount":true,"calendarEventId":"gcal1","calendarSynced":true}]},
           {"id":"p2","name":"Ravi & Meena","relation":"Friend","phone":"","color":2,"notes":"",
            "events":[{"id":"e2","type":"anniversary","customName":"","date":"2018-12-08","yearKnown":true,"yearly":true,
                       "remindDays":[7],"syncCalendar":false,"showCount":true,"calendarEventId":"","calendarSynced":false},
                      {"id":"e3","type":"custom","customName":"Housewarming","date":"2000-06-01","yearKnown":false,"yearly":true,
                       "remindDays":[],"syncCalendar":true,"showCount":false,"calendarEventId":"","calendarSynced":false}]}
         ]}
    """.trimIndent()

    @Test fun loadsVersion11DataCompletely() {
        val d = Store.fromJson(v11)
        assertEquals("Prabhu", d.profile.name)
        assertEquals(LocalDate.of(1990, 1, 15), d.profile.dob)
        assertEquals(2, d.people.size)
        val a = d.people[0]
        assertEquals("Arunthathi T", a.name); assertEquals("Wife", a.relation); assertEquals("9876543210", a.phone)
        assertEquals("likes jasmine", a.notes); assertEquals(1764000000001, a.photo); assertEquals("", a.group)
        val e1 = a.events.single()
        assertEquals(EventType.BIRTHDAY, e1.type); assertEquals(LocalDate.of(1993, 3, 30), e1.date)
        assertEquals("gcal1", e1.calendarEventId); assertTrue(e1.calendarSynced)
        assertEquals(listOf(0, 1), e1.remindDays)
        val b = d.people[1]
        assertEquals(2, b.events.size)
        assertEquals("Housewarming", b.events[1].customName)
        assertEquals(false, b.events[1].yearKnown)
        assertEquals(listOf("abc"), d.pendingCalendarDeletes)
        assertEquals("Happy Birthday {name}!", d.wishDefaults["birthday"])
        assertEquals(DEFAULT_GROUPS, d.groups)            // new in 1.2 → defaults
        assertTrue(d.wishLog.isEmpty())
    }

    @Test fun saveAndLoadGivesTheSameData() {
        val d = Store.fromJson(v11).let {
            it.copy(
                groups = it.groups + "Temple",
                people = it.people.map { p -> p.copy(group = "Family") } + Person(
                    id = "p3", name = "Amma", events = listOf(
                        Event(id = "e4", type = EventType.STAR, date = LocalDate.of(1962, 12, 3), starIndex = 5, tamilMonth = 7, birthTime = "06:30"),
                    ),
                ),
                wishLog = listOf(WishLogEntry("p1", "e1", LocalDate.of(2026, 3, 30), "video")),
            )
        }
        val again = Store.fromJson(Store.toJson(d))
        assertEquals(d, again)
    }

    @Test fun oneBrokenEntryDoesNotLoseOthers() {
        val broken = v11.replace("\"date\":\"2018-12-08\"", "\"date\":\"not-a-date\"")
            .replace("\"events\":[{\"id\":\"e1\"", "\"events\":\"oops\",\"zz\":[{\"id\":\"e1\"")
        val d = Store.fromJson(broken)
        assertEquals(2, d.people.size)                       // nobody lost
        assertEquals(0, d.people[0].events.size)             // only the unreadable part is skipped
        assertEquals(listOf("e3"), d.people[1].events.map { it.id })
    }

    @Test fun unknownEventTypeBecomesCustom() {
        val d = Store.fromJson(v11.replace("\"type\":\"custom\"", "\"type\":\"future-type\""))
        assertEquals(EventType.CUSTOM, d.people[1].events[1].type)
    }

    @Test fun nextBirthdayAndLeapDay() {
        val today = LocalDate.of(2026, 12, 14)
        val bd = Event(date = LocalDate.of(1993, 3, 30))
        assertEquals(LocalDate.of(2027, 3, 30), DateMath.next(bd, today))
        val leap = Event(date = LocalDate.of(2000, 2, 29))
        assertEquals(LocalDate.of(2027, 2, 28), DateMath.next(leap, today))
        val once = Event(date = LocalDate.of(2026, 1, 1), yearly = false)
        assertEquals(null, DateMath.next(once, today))
        assertEquals(34, DateMath.occurrence(Person(name = "A"), bd, today).count)
    }

    @Test fun emptyDataRoundTrip() {
        assertEquals(AppData(profile = Profile()), Store.fromJson(Store.toJson(AppData())))
    }
}
