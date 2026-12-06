package com.netgician.gardenplan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class DatedJob(val job: Occurrence, val label: String)

data class WeekData(
    val banner: String?,
    val today: List<Occurrence>,
    /** Not checked off, window over within the last 14 days. Shown folded under Today. */
    val missed: List<Occurrence>,
    val week: List<DatedJob>,
    val coming: List<DatedJob>,
    val ready: List<String>,
    /** Ongoing activities (picking, canning) whose window is open today. No checkbox, never missed. */
    val going: List<Occurrence> = emptyList(),
)

/** All jobs around [today], across the year boundary. */
fun jobsAround(garden: Garden, today: LocalDate): List<Occurrence> =
    (today.year - 1..today.year + 1).flatMap { garden.occurrences(it) }.distinctBy { it.key }

/** For a repeating job (like the twice-weekly bug check), only its next open day is listed. */
fun nextOfEachSeries(jobs: List<Occurrence>, done: Set<String>, today: LocalDate): List<Occurrence> {
    val (series, single) = jobs.partition { it.series != null }
    val next = series.groupBy { it.series }.values.mapNotNull { list ->
        list.filter { it.on == today || (it.on > today && it.key !in done) }.minByOrNull { it.on }
    }
    return (single + next).sortedWith(compareBy({ it.on }, { it.category.ordinal }, { it.title }))
}

fun buildWeek(garden: Garden, user: UserState, today: LocalDate): WeekData {
    val done = user.checked
    // "Ready to pick" notices aren't jobs; they only feed the Ready-to-pick line and a notification.
    // Ongoing activities (picking, canning) aren't jobs either: they get their own "Going on now" list.
    val all = nextOfEachSeries(jobsAround(garden, today), done, today).filterNot { it.info }
    val going = all.filter { it.ongoing && it.start <= today && it.end >= today }
    val upcomingOngoing = all.filter { it.ongoing && it.start > today && it.start <= today.plusDays(21) }
        .map { DatedJob(it, it.start.format(SHORT_DAY)) }
    val jobs = all.filter { it.checkable }
    val snoozedToday = user.snoozed.filterValues { it == today }.keys
    val todayJobs = jobs.filter { it.on == today || (it.key in snoozedToday && it.key !in done) }
    val todayKeys = todayJobs.map { it.key }.toSet()
    val weekEnd = today.plusDays(6)
    val week = ArrayList<DatedJob>()
    // Missed: window (or one-time date) ended in the last 14 days and still open.
    val missed = jobs.filter { it.key !in done && it.key !in todayKeys && it.end < today && it.end >= today.minusDays(14) }
        .sortedBy { it.end }
    // Due earlier, still open, window not over yet.
    jobs.filter { it.key !in done && it.key !in todayKeys && it.on < today && it.end >= today }
        .sortedBy { it.end }
        .forEach { week += DatedJob(it, "By ${it.end.short()}") }
    jobs.filter { it.on > today && it.on <= weekEnd }
        .forEach { week += DatedJob(it, it.on.format(WEEKDAY_NUM)) }
    val coming = (jobs.filter { it.on > weekEnd && it.on <= today.plusDays(21) }
        .map { DatedJob(it, it.on.format(SHORT_DAY)) } + upcomingOngoing)
        .sortedBy { it.job.on }
    return WeekData(banner(garden, today), todayJobs, missed, week, coming, garden.readyToPick(today), going)
}

fun banner(garden: Garden, today: LocalDate): String? {
    val ff = garden.plan.firstFall
    if (ff != null && garden.plan.reset.isNotEmpty() && today < ff.takeover) {
        return "Garden reset in progress. The beds go in ${ff.takeover.short()}, ${ff.takeover.year}."
    }
    if (today.monthValue == 12) return "Rotation shifts this month. Next year's beds are on the Beds tab."
    val lf = garden.lastFrost(today.year)
    val toLast = ChronoUnit.DAYS.between(today, lf)
    if (toLast in 1..120) return "Last frost about ${lf.short()}: $toLast days away"
    if (toLast == 0L) return "Last frost is about today. Warm crops go in two weeks from now."
    val fst = garden.firstFrost(today.year)
    val toFirst = ChronoUnit.DAYS.between(today, fst)
    if (toFirst in 1..60) return "First frost about ${fst.short()}: $toFirst days away"
    return null
}

@Composable
fun WeekScreen(
    garden: Garden,
    user: UserState,
    today: LocalDate,
    onToggle: (String) -> Unit,
    onSettings: () -> Unit,
    updateBanner: String? = null,
    onUpdateBanner: () -> Unit = {},
) {
    val g = LocalGarden.current
    val data = buildWeek(garden, user, today)
    var showMissed by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ScreenHeader("This week", subtitle = today.format(LONG_DATE), onSettings = onSettings) }
        if (updateBanner != null) item {
            Column(Modifier.fillMaxWidth().card(g)) {
                SettingsRow(updateBanner, onClick = onUpdateBanner)
            }
        }
        data.banner?.let { b -> item { Banner(b) } }

        item { SectionLabel("Today") }
        if (data.today.isEmpty()) item { Text("Nothing due today.", fontSize = g.fsS, color = g.muted, modifier = Modifier.padding(4.dp)) }
        data.today.forEach { job ->
            item(key = "t-" + job.key) {
                JobRow(job, job.key in user.checked, { onToggle(job.key) }, showChips = true, modifier = Modifier.card(g))
            }
        }
        if (data.missed.isNotEmpty()) item {
            val n = data.missed.size
            Column(Modifier.fillMaxWidth().card(g)) {
                SettingsRow(
                    "$n earlier ${if (n == 1) "job" else "jobs"} not checked off",
                    value = if (showMissed) "Hide" else "Show",
                    onClick = { showMissed = !showMissed },
                )
                if (showMissed) data.missed.forEach { job ->
                    Divider()
                    JobRow(job, job.key in user.checked, { onToggle(job.key) }, dayLabel = job.end.short(), inset = true)
                }
            }
        }
        if (data.going.isNotEmpty()) {
            item { SectionLabel("Going on now") }
            item {
                JobGroup {
                    data.going.forEachIndexed { i, job ->
                        if (i > 0) Divider()
                        OngoingRow(job)
                    }
                }
            }
        }
        if (data.ready.isNotEmpty()) item {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = g.ink)) { append("Ready to pick: ") }
                    append(Garden.listText(data.ready.map { it.lowercase() }))
                },
                fontSize = g.fsS, color = g.muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }

        item { SectionLabel("This week") }
        if (data.week.isEmpty()) item { Text("Nothing else this week.", fontSize = g.fsS, color = g.muted, modifier = Modifier.padding(4.dp)) }
        else item {
            JobGroup {
                data.week.forEachIndexed { i, d ->
                    if (i > 0) Divider()
                    JobRow(d.job, d.job.key in user.checked, { onToggle(d.job.key) }, dayLabel = d.label, inset = true)
                }
            }
        }

        if (data.coming.isNotEmpty()) {
            item { SectionLabel("Coming up") }
            data.coming.forEach { d -> item(key = "c-" + d.job.key) { ComingRow(d) } }
        }
    }
}

@Composable
private fun ComingRow(d: DatedJob) {
    val g = LocalGarden.current
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    color = g.line, cornerRadius = CornerRadius(g.radius.toPx()),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
                )
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(d.label, fontSize = g.fsS, fontWeight = FontWeight.Bold, color = g.ink)
        Text(d.job.title, fontSize = g.fsS, color = g.muted, modifier = Modifier.weight(1f))
    }
}
