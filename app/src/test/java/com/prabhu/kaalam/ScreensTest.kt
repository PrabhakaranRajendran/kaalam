package com.prabhu.kaalam

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import com.prabhu.kaalam.data.AppData
import com.prabhu.kaalam.data.Event
import com.prabhu.kaalam.data.EventType
import com.prabhu.kaalam.data.Person
import com.prabhu.kaalam.data.Profile
import com.prabhu.kaalam.data.Repo
import com.prabhu.kaalam.security.Prefs
import com.prabhu.kaalam.ui.Accent
import com.prabhu.kaalam.ui.AppState
import com.prabhu.kaalam.ui.Mode
import com.prabhu.kaalam.ui.Route
import com.prabhu.kaalam.ui.ThemeState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Opens the real screens (catches crashes) and saves screenshots to build/previews. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w392dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    private val out = File("build/previews").apply { mkdirs() }

    private fun sample() = AppData(
        profile = Profile("Prabhu", LocalDate.of(1990, 1, 15)),
        people = listOf(
            Person(id = "p1", name = "Arunthathi T", relation = "Wife", group = "Family", color = 1,
                events = listOf(Event(id = "e1", date = LocalDate.of(1993, 3, 30)))),
            Person(id = "p2", name = "Amma", relation = "Mother", group = "Family", color = 0,
                events = listOf(Event(id = "e2", date = LocalDate.of(1966, 12, 20)),
                    Event(id = "e2s", type = EventType.STAR, date = LocalDate.of(1966, 12, 20), starIndex = 5, tamilMonth = 8))),
            Person(id = "p3", name = "Ravi & Meena", group = "Friends", color = 2,
                events = listOf(Event(id = "e3", type = EventType.ANNIVERSARY, date = LocalDate.of(2001, 1, 8)))),
            Person(id = "p4", name = "Kavya", group = "Office", color = 3, events = listOf(Event(id = "e4", date = LocalDate.of(1995, 2, 14)))),
        ),
    )

    private fun shot(route: Route, name: String, dark: Boolean = false, accent: Accent = Accent.TEAL) {
        val app = RuntimeEnvironment.getApplication()
        Boot.init(app)
        Repo.replaceAll(sample())
        Prefs.pinHash = "x"; Prefs.wrappedKey = "x"; Prefs.lockAdmin = false; Prefs.animations = false
        Prefs.themeAccent = accent.name; Prefs.themeMode = if (dark) Mode.DARK.name else Mode.LIGHT.name
        AppState.locked = false
        AppState.initialRoute = route
        val ctl = Robolectric.buildActivity(MainActivity::class.java).setup()
        repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300)) }
        val v = ctl.get().window.decorView
        val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(out, "6_screen_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        ctl.pause().stop().destroy()
    }

    @Test fun screens() {
        shot(Route.Home, "01_home")
        shot(Route.People, "02_people")
        shot(Route.PersonDetail("p2"), "03_person")
        shot(Route.EditEvent("p2", null, EventType.STAR.key), "04_add_star")
        shot(Route.Wish("p1", "e1"), "05_wish")
        shot(Route.Reports, "06_reports")
        shot(Route.Admin, "07_admin")
        shot(Route.Appearance, "08_appearance")
        shot(Route.Characters, "09_characters")
        shot(Route.Home, "10_home_dark", dark = true, accent = Accent.OCEAN)
        shot(Route.Calendar, "11_calendar_dark", dark = true, accent = Accent.ROSE)
    }
}
