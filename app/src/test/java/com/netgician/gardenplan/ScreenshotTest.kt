package com.netgician.gardenplan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * Renders each screen at Pixel size with fixed dates so they can be compared with the mockups.
 * Run with: ./gradlew recordRoborazziDebug  (images land in app/build/outputs/roborazzi)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    private val plan = Plan.parse(File("src/main/assets/plan.json").readText())
    private val garden = Garden(plan, Settings().frost)
    private val day = LocalDate.of(2028, 2, 15)
    private val user = UserState()

    private fun shot(name: String, tab: Tab?, content: @Composable () -> Unit) {
        for (dark in listOf(false, true)) {
            captureRoboImage(filePath = "build/outputs/roborazzi/$name-${if (dark) "dark" else "light"}.png") {
                GardenTheme(dark = dark) {
                    Column(Modifier.fillMaxSize().background(LocalGarden.current.bg)) {
                        Box(Modifier.weight(1f)) { content() }
                        if (tab != null) BottomNav(tab) {}
                    }
                }
            }
        }
    }

    @Test fun week() = shot("1-week", Tab.WEEK) {
        WeekScreen(garden, user, day, {}, {})
    }

    @Test fun calendar() = shot("2-calendar", Tab.CALENDAR) {
        CalendarScreen(garden, user, day, {}, {}, initialMonth = YearMonth.of(2028, 2))
    }

    @Test fun bedsSummer() = shot("3-beds-summer", Tab.BEDS) {
        BedsScreen(garden, day, {}, initialYear = 2028, initialSeason = Season.SUMMER, initialBed = "N-W")
    }

    @Test fun bedsFall() = shot("4-beds-fall", Tab.BEDS) {
        BedsScreen(garden, day, {}, initialYear = 2028, initialSeason = Season.FALL, initialBed = "M-W")
    }

    @Test fun bedsSpring() = shot("5-beds-spring", Tab.BEDS) {
        BedsScreen(garden, day, {}, initialYear = 2028, initialSeason = Season.SPRING, initialBed = "N-E")
    }

    @Test fun crops() = shot("6-crops", Tab.CROPS) {
        CropsScreen(garden, day, {}, {})
    }

    @Test fun cropDetail() = shot("7-crop-tomatoes", Tab.CROPS) {
        CropDetailScreen(garden, day, "tomato") {}
    }

    @Test fun settings() = shot("8-settings", null) {
        SettingsScreen(
            settings = Settings(),
            update = UpdateUi("1.0.0", "last checked Feb 14, 2028"),
            notificationsAllowed = true,
            onChange = {}, onCheckUpdate = {}, onInstall = {}, onOpenNotificationSettings = {}, onBack = {},
        )
    }

    @Test fun notification() = shot("9-notification", null) {
        val job = garden.occurrences(2028).first { it.key == "feb-sow-quick-greens@2028" }
        Box(Modifier.padding(16.dp)) { NotificationPreview(job.title, job.how, "7:00 AM") }
    }

    @Test fun aprilWeek() = shot("11-week-apr-2028", Tab.WEEK) {
        WeekScreen(garden, user, LocalDate.of(2028, 4, 3), {}, {})
    }

    @Test fun aprilWeek10() = shot("13-week-apr10-2028", Tab.WEEK) {
        WeekScreen(garden, user, LocalDate.of(2028, 4, 10), {}, {})
    }

    @Test fun calendarApril() = shot("14-calendar-apr-2028", Tab.CALENDAR) {
        CalendarScreen(garden, user, LocalDate.of(2028, 4, 10), {}, {}, initialMonth = YearMonth.of(2028, 4))
    }

    @Test fun resetWeek() = shot("10-week-dec-2026", Tab.WEEK) {
        WeekScreen(garden, user, LocalDate.of(2026, 12, 10), {}, {})
    }

    @Test fun resetWeekJan() = shot("12-week-jan-2027", Tab.WEEK) {
        WeekScreen(garden, user, LocalDate.of(2027, 1, 7), {}, {})
    }
}
