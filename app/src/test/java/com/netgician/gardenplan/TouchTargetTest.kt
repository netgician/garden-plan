package com.netgician.gardenplan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max

/**
 * Every tappable thing on every screen, at Pixel 10 size (412 x 915 dp):
 *  - is at least 48 x 48 dp,
 *  - doesn't overlap another tappable thing (a parent and its own child don't count),
 *  - and sits at least 8 dp from its neighbours.
 * Each screen is scrolled top to bottom so off-screen rows get checked too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class TouchTargetTest {
    @get:Rule val rule = createComposeRule()

    private val plan = Plan.parse(File("src/main/assets/plan.json").readText())
    private val garden = Garden(plan, Settings().frost)
    private val day = LocalDate.of(2028, 2, 15)

    private fun check(tab: Tab?, content: @Composable () -> Unit) {
        val (checked, problems) = collect(tab, content)
        assertTrue("No tappable elements found", checked > 0)
        assertTrue("Touch target problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private fun collect(tab: Tab?, content: @Composable () -> Unit): Pair<Int, Set<String>> {
        rule.setContent {
            GardenTheme(dark = false) {
                Column(Modifier.fillMaxSize().background(LocalGarden.current.bg)) {
                    Box(Modifier.weight(1f)) { content() }
                    if (tab != null) BottomNav(tab) {}
                }
            }
        }
        rule.waitForIdle()
        val problems = LinkedHashSet<String>()
        var checked = 0
        repeat(10) {
            val nodes = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            checked += nodes.size
            problems += findProblems(nodes)
            val scroll = rule.onAllNodes(hasScrollAction())
            if (scroll.fetchSemanticsNodes().isEmpty()) return@repeat
            scroll[0].performTouchInput { swipeUp() }
            rule.mainClock.advanceTimeBy(3_000)
            rule.waitForIdle()
        }
        return checked to problems
    }

    private fun label(n: SemanticsNode): String {
        val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
        val desc = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        return listOfNotNull(text, desc).joinToString(" / ").ifBlank { "node ${n.id}" }.take(80)
    }

    private fun isAncestor(a: SemanticsNode, b: SemanticsNode): Boolean {
        var p = b.parent
        while (p != null) { if (p.id == a.id) return true; p = p.parent }
        return false
    }

    /** The scrolling list a node lives in (null for fixed things like the bottom bar). */
    private fun scrollParent(n: SemanticsNode): Int? {
        var p = n.parent
        while (p != null) {
            if (p.config.contains(SemanticsActions.ScrollBy)) return p.id
            p = p.parent
        }
        return null
    }

    private fun findProblems(nodes: List<SemanticsNode>): List<String> {
        val density = rule.density.density
        val out = ArrayList<String>()
        val full = nodes.map { n -> Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat())) }
        val visible = nodes.map { it.boundsInRoot }
        // Fully on screen: not cut off by the scrolling list's edges.
        val whole = nodes.indices.map { i ->
            val a = full[i]; val v = visible[i]
            v.width >= a.width - 1f && v.height >= a.height - 1f
        }
        for (i in nodes.indices) {
            if (!whole[i]) continue
            val w = full[i].width / density
            val h = full[i].height / density
            if (w < 47.5f || h < 47.5f) out += "Smaller than 48 dp (%.1f x %.1f dp): %s".format(w, h, label(nodes[i]))
        }
        for (i in nodes.indices) for (j in i + 1 until nodes.size) {
            if (isAncestor(nodes[i], nodes[j]) || isAncestor(nodes[j], nodes[i])) continue
            val a = visible[i]; val b = visible[j]
            if (a.isEmpty || b.isEmpty) continue
            // Rows sliding out of a scrolled list can linger as slivers at the edge; skip those.
            if (a.height < full[i].height * 0.5f || b.height < full[j].height * 0.5f) continue
            val ix = a.intersect(b)
            if (ix.width > 0.5f && ix.height > 0.5f) {
                fun dp(r: Rect) = "[%.0f,%.0f %.0fx%.0f dp]".format(r.left / density, r.top / density, r.width / density, r.height / density)
                out += "Overlap: ${label(nodes[i])} ${dp(a)} full ${dp(full[i])}  <>  ${label(nodes[j])} ${dp(b)} full ${dp(full[j])}"
                continue
            }
            if (!whole[i] || !whole[j]) continue
            // A list row can scroll right up to a fixed bar; spacing only matters within the same layer.
            if (scrollParent(nodes[i]) != scrollParent(nodes[j])) continue
            val dx = max(0f, max(a.left - b.right, b.left - a.right)) / density
            val dy = max(0f, max(a.top - b.bottom, b.top - a.bottom)) / density
            val gap = max(dx, dy)
            if (gap < 7.5f) out += "Less than 8 dp apart (%.1f dp): %s  <>  %s".format(gap, label(nodes[i]), label(nodes[j]))
        }
        return out
    }

    /** The checker itself must catch a too-small, too-close pair of buttons. */
    @Test fun checkerCatchesBadTargets() {
        val (_, problems) = collect(null) {
            Row(Modifier.padding(40.dp)) {
                Box(Modifier.size(30.dp).clickable(onClickLabel = "a") {}.semantics { contentDescription = "Small A" })
                Box(Modifier.padding(start = 2.dp).size(48.dp).clickable {}.semantics { contentDescription = "Close B" })
            }
        }
        assertTrue(problems.toString(), problems.any { it.startsWith("Smaller than 48 dp") && it.contains("Small A") })
        assertTrue(problems.toString(), problems.any { it.startsWith("Less than 8 dp apart") && it.contains("Close B") })
    }

    @Test fun week() = check(Tab.WEEK) { WeekScreen(garden, UserState(), day, {}, {}) }

    @Test fun weekInApril() = check(Tab.WEEK) { WeekScreen(garden, UserState(), LocalDate.of(2028, 4, 3), {}, {}) }

    @Test fun weekInAprilWithOngoing() = check(Tab.WEEK) { WeekScreen(garden, UserState(), LocalDate.of(2028, 4, 10), {}, {}) }

    /** The "Show more" links are real targets: found, at least 48 dp, and tapping one never checks the card. */
    @Test fun showMoreLinksAreBigEnough() {
        var toggled = false
        rule.setContent {
            GardenTheme(dark = false) { WeekScreen(garden, UserState(), LocalDate.of(2028, 4, 5), { toggled = true }, {}) }
        }
        rule.waitForIdle()
        val links = rule.onAllNodes(hasClickAction() and hasText("Show more")).fetchSemanticsNodes()
        assertTrue("No Show more links found", links.isNotEmpty())
        val density = rule.density.density
        for (n in links) {
            val w = n.size.width / density
            val h = n.size.height / density
            assertTrue("Show more is %.1f x %.1f dp".format(w, h), w >= 47.5f && h >= 47.5f)
        }
        rule.onAllNodes(hasClickAction() and hasText("Show more"))[0].performClick()
        rule.waitForIdle()
        assertTrue("Show more toggled the card", !toggled)
        assertTrue(rule.onAllNodes(hasClickAction() and hasText("Show less")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun weekDuringReset() = check(Tab.WEEK) { WeekScreen(garden, UserState(), LocalDate.of(2026, 12, 10), {}, {}) }

    @Test fun weekWithUpdate() = check(Tab.WEEK) {
        WeekScreen(garden, UserState(), day, {}, {}, updateBanner = "Version 1.0.1 is ready to install")
    }

    @Test fun calendar() = check(Tab.CALENDAR) {
        CalendarScreen(garden, UserState(), day, {}, {}, initialMonth = YearMonth.of(2028, 2))
    }

    @Test fun beds() = check(Tab.BEDS) {
        BedsScreen(garden, day, {}, initialYear = 2028, initialSeason = Season.SUMMER)
    }

    @Test fun crops() = check(Tab.CROPS) { CropsScreen(garden, day, {}, {}) }

    @Test fun cropDetail() = check(Tab.CROPS) { CropDetailScreen(garden, day, "tomato") {} }

    @Test fun settings() = check(null) {
        SettingsScreen(
            settings = Settings(),
            update = UpdateUi("1.0.0", "last checked Feb 14, 2028"),
            notificationsAllowed = false,
            onChange = {}, onCheckUpdate = {}, onInstall = {}, onOpenNotificationSettings = {}, onBack = {},
        )
    }

    @Test fun settingsWithUpdate() = check(null) {
        SettingsScreen(
            settings = Settings(),
            update = UpdateUi("1.0.0", "update found", available = UpdateInfo("v1.0.1", 10001, "https://example.com/a.apk")),
            notificationsAllowed = true,
            onChange = {}, onCheckUpdate = {}, onInstall = {}, onOpenNotificationSettings = {}, onBack = {},
        )
    }
}
