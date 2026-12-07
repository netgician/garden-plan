package com.netgician.gardenplan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth

class PlanEngineTest {
    private val plan = Plan.parse(File("src/main/assets/plan.json").readText())
    private val garden = Garden(plan, Settings().frost)

    private fun window(crop: String, id: String) = plan.crop(crop)!!.window(id)!!

    @Test fun defaultDatesMatchThePlan() {
        assertEquals(LocalDate.of(2028, 2, 18), garden.date(window("tomato", "start").start, 2028))
        assertEquals(LocalDate.of(2028, 4, 15), garden.date(window("tomato", "plant").start, 2028))
        assertEquals(LocalDate.of(2027, 8, 15), garden.date(window("collards", "fallPlant").start, 2027))
        assertEquals(LocalDate.of(2029, 11, 1), garden.date(window("cabbage", "fallHarvest").start, 2029))
    }

    @Test fun leapYearKeepsCalendarDates() {
        // 2028 is a leap year; Jan-Feb dates must not drift a day.
        assertEquals(LocalDate.of(2028, 1, 10), garden.date(window("cabbage", "springStart").start, 2028))
        assertEquals(LocalDate.of(2028, 2, 15), garden.date(window("lettuce", "springPlant").start, 2028))
        assertEquals(LocalDate.of(2028, 2, 28), garden.date(window("blueberry", "plant").end, 2028))
    }

    @Test fun customFrostDatesShiftTheirAnchors() {
        val late = Garden(plan, Frost(MonthDay.of(4, 11), MonthDay.of(10, 26)))
        assertEquals(LocalDate.of(2028, 2, 28), late.date(window("tomato", "start").start, 2028))
        assertEquals(LocalDate.of(2028, 4, 25), late.date(window("tomato", "plant").start, 2028))
        assertEquals(LocalDate.of(2028, 10, 5), late.date(window("garlic", "plant").start, 2028))
        // Fixed dates never move.
        assertEquals(LocalDate.of(2028, 5, 25), late.date(window("garlic", "harvest").start, 2028))
    }

    @Test fun rotationFollowsTheTable() {
        val expect = mapOf(
            2028 to listOf("tomato", "bean", "sweetPotato"),
            2029 to listOf("sweetPotato", "tomato", "bean"),
            2030 to listOf("bean", "sweetPotato", "tomato"),
        )
        for (y in 2028..2033) {
            val rows = expect.getValue(2028 + (y - 2028) % 3)
            assertEquals(rows, listOf("N", "M", "S").map { garden.groupOf(it, y) })
        }
        assertEquals(setOf("N-W", "N-E", "M-W"), garden.trellisBeds(2028).toSet())
        assertEquals(setOf("M-W", "M-E", "S-W"), garden.trellisBeds(2029).toSet())
    }

    @Test fun firstFall2027() {
        fun crops(bed: String) = garden.bedItems(bed, 2027, Season.FALL).map { it.crop.id }
        assertEquals(listOf("kale"), crops("N-W"))
        assertEquals(20, garden.bedItems("N-W", 2027, Season.FALL).single().planting.count)
        assertEquals(listOf("turnip", "mustard"), crops("N-E"))
        assertEquals(listOf("garlic", "onion"), crops("M-W"))
        assertEquals(listOf("cabbage", "broccoli"), crops("S-W"))
        assertEquals(listOf("collards", "kale"), crops("S-E"))
        assertTrue(crops("RB2").contains("strawberry"))
    }

    @Test fun rawRuleSpring2028() {
        assertEquals(listOf("mustard", "turnip"), garden.bedItems("N-E", 2028, Season.SPRING).map { it.crop.id })
        // North-West is still full of last fall's kale, so the quick greens skip it.
        val nw = garden.bedItems("N-W", 2028, Season.SPRING)
        assertEquals(listOf("kale"), nw.map { it.crop.id })
        assertTrue(nw.single().carried)
        assertTrue(garden.bedItems("RB1", 2028, Season.SPRING).map { it.crop.id }.containsAll(listOf("radish", "lettuce")))
    }

    @Test fun rawRuleFall2028() {
        val mw = garden.bedItems("M-W", 2028, Season.FALL)
        assertEquals(listOf("kale"), mw.map { it.crop.id })
        assertEquals(20, mw.single().planting.count)
        assertTrue(garden.bedItems("S-W", 2029, Season.FALL).any { it.crop.id == "carrot" })
    }

    @Test fun noRawCropInTheGroundBeforeTheRuleEnds() {
        val inGround = plan.beds.filter { it.kind == "inGround" }
        for (y in 2027..2030) for (b in inGround) for (s in Season.entries) for (item in garden.bedItems(b.id, y, s)) {
            if (!item.crop.rawRule) continue
            val firstPick = garden.harvestRanges(item).minOf { it.start }
            assertFalse("${item.crop.id} in ${b.id} $s $y picked $firstPick", firstPick < plan.rawRuleUntil)
        }
    }

    @Test fun jobsUseThisYearsRowNames() {
        val jobs = garden.occurrences(2028)
        val greens = jobs.first { it.key == "feb-sow-quick-greens@2028" }
        assertEquals("Sow mustard and turnips in the North row", greens.title)
        assertEquals(LocalDate.of(2028, 2, 15), greens.start)
        val brassicas = jobs.first { it.key == "mar-set-brassicas@2028" }
        assertTrue(brassicas.how, brassicas.how.contains("South row"))
        assertTrue(jobs.none { it.key.startsWith("aug-sow-carrots") })
        // No internal ids or labels leak into what the user reads.
        for (j in garden.occurrences(2027) + jobs + garden.occurrences(2029)) {
            assertFalse(j.title, Regex("""[a-z]+_[a-z]+|@|RAW RULE|reset2027|sweetPotato""").containsMatchIn(j.title + " " + j.how))
        }
    }

    @Test fun kaleSeedCountIn2027And2028() {
        for (y in listOf(2027, 2028)) {
            val kale = garden.occurrences(y).firstOrNull { it.key == "jul-start-kale@$y" } ?: continue
            assertTrue(kale.how, kale.how.contains("50 kale"))
        }
    }

    @Test fun resetScheduleIsDatedAndEndsAtBedSetup() {
        if (plan.reset.isEmpty()) return
        val dates = plan.reset.map { it.start }
        assertEquals(LocalDate.of(2026, 12, 12), dates.min())
        assertEquals(DayOfWeek.SATURDAY, dates.min().dayOfWeek)
        assertTrue(dates.max() <= LocalDate.of(2027, 8, 15))
        // Yearly jobs don't duplicate the reset schedule before the beds go in.
        val ff = plan.firstFall!!
        assertTrue(garden.occurrences(2027).none { !it.key.startsWith("reset:") && it.start < ff.takeover })
    }

    @Test fun chardStaysInRaisedBed1() {
        assertEquals(listOf("chard", "basil"), garden.bedItems("RB1", 2028, Season.SUMMER).map { it.crop.id })
        assertTrue(garden.bedItems("RB1", 2028, Season.FALL).any { it.crop.id == "chard" })
        assertTrue(garden.bedItems("RB2", 2028, Season.SUMMER).isEmpty())
    }

    @Test fun weekOfFeb15_2028() {
        val week = buildWeek(garden, UserState(), LocalDate.of(2028, 2, 15))
        val todayKeys = week.today.map { it.key }
        assertTrue(todayKeys.toString(), "feb-sow-quick-greens@2028" in todayKeys)
        assertTrue(todayKeys.toString(), "feb-sow-rb1@2028" in todayKeys)
        assertTrue(week.ready.containsAll(listOf("Collards", "Kale")))
        assertTrue(week.week.any { it.job.key == "feb-plant-blueberries@2028" && it.label == "By Feb 28" })
        // Tomatoes are reminded on Feb 18 (notifyOn), not the window start.
        assertTrue(week.week.map { it.job.key to it.label }.toString(),
            week.week.any { it.job.key == "feb-start-tomatoes@2028" && it.label == "Fri 18" })
        assertEquals("Last frost about Apr 1: 46 days away", banner(garden, LocalDate.of(2028, 2, 15)))
    }

    @Test fun calendarBarsForFebruary2028() {
        val bars = garden.monthBars(java.time.YearMonth.of(2028, 2))
        val labels = bars.map { "${it.type}:${it.label}" }
        assertTrue(labels.toString(), "S:Tomatoes" in labels)
        assertTrue(labels.toString(), labels.any { it.startsWith("P:Blueberries") })
        assertTrue(labels.toString(), "H:Collards, kale" in labels)
        assertTrue(labels.toString(), "S:Cabbage, broccoli" in labels)
    }

    @Test fun repeatingJobsFallOnTheirWeekdays() {
        val json = """
            {"tasks":[{"id":"bug-check","title":"Bug check","how":"Look under leaves.","category":"upkeep","fromYear":2028,
              "window":{"start":{"md":"04-01","anchor":"lastFrost"},"end":{"md":"10-31","anchor":"fixed"}},
              "repeat":{"daysOfWeek":["WED","SAT"]}}]}
        """.trimIndent()
        val g = Garden(Plan.parse(json), Settings().frost)
        val bugs = g.occurrences(2028).filter { it.series == "bug-check" }
        assertEquals(61, bugs.size)
        assertEquals(LocalDate.of(2028, 4, 1), bugs.first().on) // a Saturday
        assertEquals(LocalDate.of(2028, 4, 5), bugs.first { it.on.dayOfWeek == DayOfWeek.WEDNESDAY }.on)
        assertTrue(bugs.all { it.on.dayOfWeek == DayOfWeek.WEDNESDAY || it.on.dayOfWeek == DayOfWeek.SATURDAY })
        assertEquals(bugs.size, bugs.map { it.key }.toSet().size)
        assertTrue(bugs.all { it.category == Category.UPKEEP })
        // Only the next open day shows on This week.
        val monday = LocalDate.of(2028, 4, 3)
        val week = buildWeek(g, UserState(), monday)
        val listed = week.today.map { it.key } + week.week.map { it.job.key } + week.coming.map { it.job.key }
        assertEquals(listOf("bug-check@2028-04-05"), listed.filter { it.startsWith("bug-check") })
        assertEquals("Wed 5", week.week.first { it.job.key == "bug-check@2028-04-05" }.label)
        // Checking it off moves the list on to Saturday.
        val after = buildWeek(g, UserState(checked = setOf("bug-check@2028-04-05")), monday)
        assertTrue(after.week.any { it.job.key == "bug-check@2028-04-08" })
        // A later frost date moves the start of the window.
        val late = Garden(Plan.parse(json), Frost(MonthDay.of(4, 11), MonthDay.of(11, 5)))
        assertEquals(LocalDate.of(2028, 4, 12), late.occurrences(2028).first().on)
    }

    @Test fun realRepeatingJobsStayInsideTheirWindows() {
        for (t in plan.tasks.filter { it.repeatDays.isNotEmpty() }) {
            val y = t.onlyYear ?: 2028
            val (s, e) = garden.range(t.start, t.end, y)
            val occ = garden.occurrences(y).filter { it.series == t.id }
            assertTrue(t.id, occ.isNotEmpty())
            assertTrue(t.id, occ.all { it.on in s..e && it.on.dayOfWeek in t.repeatDays })
        }
    }

    @Test fun bugCheckInThePlan() {
        val bugs2028 = garden.occurrences(2028).filter { it.series == "apr-bug-check" }
        assertEquals(61, bugs2028.size)
        assertEquals(LocalDate.of(2028, 4, 1), bugs2028.first().on)
        assertEquals(LocalDate.of(2028, 10, 28), bugs2028.last().on)
        val bugs2027 = garden.occurrences(2027).filter { it.series == "aug-bug-check-2027" }
        assertEquals(LocalDate.of(2027, 8, 18), bugs2027.first().on)
        assertTrue(garden.occurrences(2028).none { it.series == "aug-bug-check-2027" })
    }

    @Test fun pickNoticesAreNotJobsAndMissedJobsFold() {
        val today = LocalDate.of(2028, 4, 3)
        val week = buildWeek(garden, UserState(), today)
        val listed = week.today + week.missed + week.week.map { it.job } + week.coming.map { it.job }
        assertTrue(listed.none { it.info })
        assertTrue(garden.occurrences(2028).any { it.info }) // they still exist for notifications
        assertTrue(week.missed.isNotEmpty())
        assertTrue(week.missed.all { it.end < today && it.end >= today.minusDays(14) })
        assertTrue(week.week.none { it.label == "Missed" })
        assertTrue(week.missed.none { it.key == "mar-start-peppers@2028" }) // window ended Mar 7, over 14 days ago
    }

    @Test fun ongoingTasksAreNotCheckableOrMissed() {
        val straw = garden.occurrences(2028).first { it.key == "apr-strawberries@2028" }
        assertTrue(straw.ongoing)
        assertFalse(straw.checkable)
        assertEquals(setOf("jan-harvest", "apr-strawberries", "jul-preserve", "dec-harvest-greens"),
            plan.tasks.filter { it.ongoing }.map { it.id }.toSet())

        // While its window is open it is listed under "Going on now", never as a job.
        val apr10 = buildWeek(garden, UserState(), LocalDate.of(2028, 4, 10))
        assertTrue(apr10.going.any { it.key == "apr-strawberries@2028" })
        val jobs = apr10.today + apr10.missed + apr10.week.map { it.job }
        assertTrue(jobs.none { it.ongoing })

        // After its window ends it is gone, and never counted as missed.
        val jun5 = buildWeek(garden, UserState(), LocalDate.of(2028, 6, 5))
        assertTrue(jun5.going.none { it.key == "apr-strawberries@2028" })
        assertTrue(jun5.missed.none { it.ongoing })
        val aug1 = buildWeek(garden, UserState(), LocalDate.of(2028, 8, 1))
        assertTrue(aug1.going.any { it.key == "jul-preserve@2028" })
        assertTrue(buildWeek(garden, UserState(), LocalDate.of(2028, 9, 10)).missed.none { it.ongoing })

        // Starting soon: shown in Coming up (no checkbox there), not in This week.
        val mar20 = buildWeek(garden, UserState(), LocalDate.of(2028, 3, 20))
        assertTrue(mar20.coming.any { it.job.key == "apr-strawberries@2028" })
        assertTrue(mar20.week.none { it.job.ongoing })

        // One reminder, when it starts; no "closing soon" nudge.
        assertTrue(Reminders.dueToday(garden, UserState(), LocalDate.of(2028, 4, 1)).any { it.key == "apr-strawberries@2028" })
        assertTrue(Reminders.dueToday(garden, UserState(), LocalDate.of(2028, 5, 28)).none { it.key == "apr-strawberries@2028" })

        // In the calendar they are bars, not day dots.
        val bars = ongoingBars(garden.occurrences(2028), YearMonth.of(2028, 4))
        assertTrue(bars.any { it.type == 'O' && it.label == "Pick strawberries" && it.start == LocalDate.of(2028, 4, 1) && it.end == LocalDate.of(2028, 4, 30) })
    }

    @Test fun resetSessionsKeepTheirSteps() {
        val first = garden.occurrences(2026).first { it.key.startsWith("reset:") }
        assertEquals(LocalDate.of(2026, 12, 12), first.on)
        assertEquals(6, first.steps.size)
        assertTrue(first.note!!.contains("Forest Service"))
        assertTrue(garden.occurrences(2027).any { it.key.startsWith("reset:") && it.on == LocalDate.of(2027, 1, 9) })
    }

    @Test fun versionParsing() {
        assertEquals(10203, Updater.versionCode("v1.2.3"))
        assertEquals(10000, Updater.versionCode("1.0.0"))
        assertNull(Updater.versionCode("v1.2"))
        assertNull(Updater.versionCode("v1.2.x"))
        // A saved notice for the version now installed (or older) no longer counts.
        val saved = UpdateInfo("v1.0.1", 10001, "https://example.invalid/garden-plan.apk")
        assertNull(Updater.stillNewer(saved, 10001))
        assertNull(Updater.stillNewer(saved, 10002))
        assertEquals(saved, Updater.stillNewer(saved, 10000))
        assertNull(Updater.stillNewer(null, 10000))
        val json = """{"tag_name":"v1.0.4","assets":[{"name":"garden-plan.apk","browser_download_url":"https://example.com/a.apk"}]}"""
        assertEquals(UpdateInfo("v1.0.4", 10004, "https://example.com/a.apk"), Updater.parseLatest(json))
    }
}
