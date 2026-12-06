package com.netgician.gardenplan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(
    garden: Garden,
    user: UserState,
    today: LocalDate,
    onToggle: (String) -> Unit,
    onSettings: () -> Unit,
    initialMonth: YearMonth = YearMonth.from(today),
) {
    val g = LocalGarden.current
    var month by remember { mutableStateOf(initialMonth) }
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    val jobs = remember(month, garden) {
        (month.year - 1..month.year + 1).flatMap { garden.occurrences(it) }.distinctBy { it.key }.filterNot { it.info }
    }
    // Only real jobs get a dot on their day; ongoing activities (picking, canning) show as bars.
    val byDay = jobs.filter { it.checkable }.groupBy { it.on }
    val bars = remember(month, garden) { ongoingBars(jobs, month) + garden.monthBars(month) }
    val monthName = month.month.getDisplayName(TextStyle.FULL, Locale.US)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1); picked = null }, modifier = Modifier.size(48.dp)) {
                    Icon(GardenIcons.Prev, contentDescription = "Previous month", tint = g.ink)
                }
                Text(
                    "$monthName ${month.year}", fontSize = g.fsH * 0.86f, textAlign = TextAlign.Center, color = g.ink,
                    fontWeight = if (g.dark) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(onClick = { month = month.plusMonths(1); picked = null }, modifier = Modifier.size(48.dp)) {
                    Icon(GardenIcons.Next, contentDescription = "Next month", tint = g.ink)
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onSettings, modifier = Modifier.size(48.dp)) {
                    Icon(GardenIcons.Settings, contentDescription = "Settings", tint = g.ink)
                }
            }
        }
        item { YearStrip(garden, month) }
        item { MonthGrid(month, today, picked, byDay) { picked = if (picked == it) null else it } }
        picked?.let { day ->
            item { SectionLabel("On ${day.format(SHORT_DAY)}") }
            val list = byDay[day].orEmpty()
            if (list.isEmpty()) item { Text("Nothing due this day.", fontSize = g.fsS, color = g.muted) }
            else item {
                JobGroup {
                    list.forEachIndexed { i, j ->
                        if (i > 0) Divider()
                        JobRow(j, j.key in user.checked, { onToggle(j.key) }, dayLabel = if (j.end > j.on) "By ${j.end.short()}" else null, inset = true)
                    }
                }
            }
        }
        item { SectionLabel("In $monthName") }
        if (bars.isEmpty()) item { Text("Nothing growing this month.", fontSize = g.fsS, color = g.muted) }
        bars.forEach { b -> item { BarRow(b, month) } }
        item { Legend(ongoing = bars.any { it.type == 'O' }) }
    }
}

@Composable
private fun YearStrip(garden: Garden, month: YearMonth) {
    val g = LocalGarden.current
    val year = month.year
    val days = YearMonth.of(year, 12).atEndOfMonth().dayOfYear.toFloat()
    val lf = garden.lastFrost(year)
    val ff = garden.firstFrost(year)
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = maxWidth
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (m in 1..12) {
                    val on = m == month.monthValue
                    Box(
                        Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (on) g.accent else g.surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            YearMonth.of(year, m).month.getDisplayName(TextStyle.NARROW, Locale.US),
                            fontSize = g.fsC, fontWeight = FontWeight.Bold, color = if (on) g.onAccent else g.muted,
                        )
                    }
                }
            }
            for (d in listOf(lf, ff)) {
                Box(
                    Modifier.offset(x = w * ((d.dayOfYear - 1) / days) - 1.5.dp, y = (-3).dp)
                        .width(3.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(g.ink),
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            val w = maxWidth
            Text("Last frost ${lf.short()}", fontSize = g.fsC, color = g.muted, maxLines = 1,
                modifier = Modifier.offset(x = w * ((lf.dayOfYear - 1) / days)))
            Text("First frost ${ff.short()}", fontSize = g.fsC, color = g.muted, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, picked: LocalDate?, byDay: Map<LocalDate, List<Occurrence>>, onPick: (LocalDate) -> Unit) {
    val g = LocalGarden.current
    val first = month.atDay(1)
    val lead = first.dayOfWeek.value % 7 // Sunday first
    val start = first.minusDays(lead.toLong())
    val cells = ((lead + month.lengthOfMonth() + 6) / 7) * 7
    BoxWithConstraints(Modifier.fillMaxWidth().card(g).padding(vertical = 8.dp)) {
        // 48-dp day cells with 8 dp between them (narrower only if the screen can't fit that).
        val gap = 8.dp
        val cell = minOf(48.dp, (maxWidth - gap * 6) / 7)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
                listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
                    .forEach {
                        Text(it.getDisplayName(TextStyle.NARROW, Locale.US), Modifier.width(cell), fontSize = g.fsC,
                            fontWeight = FontWeight.Bold, color = g.muted, textAlign = TextAlign.Center)
                    }
            }
            for (week in 0 until cells / 7) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
                    for (d in 0..6) {
                        val day = start.plusDays((week * 7 + d).toLong())
                        val inMonth = YearMonth.from(day) == month
                        val isToday = day == today
                        val isPicked = day == picked
                        val cats = byDay[day].orEmpty().map { it.category }.distinct().sortedBy { it.ordinal }.take(3)
                        Column(
                            Modifier.size(cell).clip(RoundedCornerShape(12.dp))
                                .selectable(selected = isPicked, onClick = { onPick(day) })
                                .semantics {
                                    contentDescription = day.format(SHORT_DAY) + if (cats.isNotEmpty()) ", has jobs" else ""
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        ) {
                            Box(
                                Modifier.size(30.dp).clip(CircleShape)
                                    .background(if (isToday) g.accent else if (isPicked) g.accentSoft else g.surface.copy(alpha = 0f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${day.dayOfMonth}", fontSize = g.fsS,
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isToday) g.onAccent else if (isPicked) g.onAccentSoft else g.ink,
                                    modifier = Modifier.alpha(if (inMonth) 1f else 0.45f),
                                )
                            }
                            Row(Modifier.height(7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                cats.forEach { Dot(it) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dot(c: Category) {
    val g = LocalGarden.current
    val m = Modifier.size(7.dp).clip(CircleShape)
    when (c) {
        Category.SEEDS -> Box(m.background(g.start).border(2.dp, g.startBorder, CircleShape))
        Category.PLANT -> Box(m.background(g.plant))
        Category.HARVEST -> Box(m.background(g.harvest))
        Category.UPKEEP -> Box(m.border(1.5.dp, g.muted, CircleShape))
    }
}

@Composable
private fun BarRow(b: Bar, month: YearMonth) {
    val g = LocalGarden.current
    val len = month.lengthOfMonth().toFloat()
    val from = (b.start.dayOfMonth - 1) / len
    val width = (b.end.dayOfMonth - b.start.dayOfMonth + 1) / len
    val (bg, fg, border) = when (b.type) {
        'S' -> Triple(g.start, g.onStart, g.startBorder)
        'P' -> Triple(g.plant, g.onPlant, g.plant)
        'O' -> Triple(g.accent, g.onAccent, g.accent)
        else -> Triple(g.harvest, g.onHarvest, g.harvest)
    }
    val label = when (b.type) { 'S' -> "Start"; 'P' -> "Plant"; 'O' -> "Ongoing"; else -> "Pick" }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(b.label, Modifier.width(118.dp), fontSize = g.fsS, fontWeight = FontWeight.SemiBold, color = g.ink,
            lineHeight = g.fsS * 1.2f, maxLines = 2, overflow = TextOverflow.Ellipsis)
        BoxWithConstraints(Modifier.weight(1f).height(24.dp).clip(RoundedCornerShape(6.dp)).background(g.surface2)) {
            val w = maxWidth
            Box(
                Modifier.offset(x = w * from).width(w * width).fillMaxHeight().clip(RoundedCornerShape(6.dp))
                    .background(bg).border(2.dp, border, RoundedCornerShape(6.dp))
                    .semantics { contentDescription = "$label ${b.start.short()} to ${b.end.short()}" },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(label, fontSize = g.fsC, fontWeight = FontWeight.Bold, color = fg, maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun Legend(ongoing: Boolean = false) {
    val g = LocalGarden.current
    FlowRow(
        Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LegendItem("Start indoors", Modifier.background(g.start).border(2.dp, g.startBorder, RoundedCornerShape(4.dp)))
        LegendItem("Plant outside", Modifier.background(g.plant))
        LegendItem("Pick", Modifier.background(g.harvest))
        if (ongoing) LegendItem("Ongoing", Modifier.background(g.accent))
    }
}

@Composable
private fun LegendItem(text: String, swatch: Modifier) {
    val g = LocalGarden.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).then(swatch))
        Text(text, fontSize = g.fsC, color = g.muted)
    }
}

/** Ongoing activities (picking strawberries, canning) as bars over the days they run in [month]. */
fun ongoingBars(jobs: List<Occurrence>, month: YearMonth): List<Bar> {
    val first = month.atDay(1)
    val last = month.atEndOfMonth()
    return jobs.filter { it.ongoing && it.end >= first && it.start <= last }
        .distinctBy { it.title to it.start }
        .map { Bar(it.title, 'O', maxOf(it.start, first), minOf(it.end, last)) }
}
