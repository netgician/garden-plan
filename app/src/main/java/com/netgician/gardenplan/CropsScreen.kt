package com.netgician.gardenplan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth

/** The year the crop screens describe: this year, or the first planting year while the garden is being reset. */
fun planYear(garden: Garden, today: LocalDate): Int = maxOf(today.year, garden.plan.firstPlanYear)

private fun section(c: Crop): String = when {
    c.group == "tomato" -> "Tomato group"
    c.group == "bean" -> "Bean group"
    c.group == "sweetPotato" -> "Sweet-potato group"
    c.perennial -> "Fruit"
    c.rawRule && (c.where.contains("Raised bed") || c.id == "strawberry") -> "Raised beds"
    else -> "Fall and spring crops"
}

private val SECTION_ORDER = listOf("Tomato group", "Bean group", "Sweet-potato group", "Fall and spring crops", "Raised beds", "Fruit")

@Composable
fun CropsScreen(garden: Garden, today: LocalDate, onSettings: () -> Unit, onOpen: (String) -> Unit) {
    val g = LocalGarden.current
    val year = planYear(garden, today)
    val crops = garden.plan.cropOrder.mapNotNull { garden.plan.crop(it) }
    val sections = crops.groupBy(::section)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ScreenHeader("Crops", onSettings = onSettings) }
        SECTION_ORDER.forEach { name ->
            val list = sections[name] ?: return@forEach
            item { SectionLabel(name) }
            item {
                JobGroup {
                    list.forEachIndexed { i, c ->
                        if (i > 0) Divider()
                        Row(
                            Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) { onOpen(c.id) }
                                .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontSize = g.fsT, fontWeight = FontWeight.Bold, color = g.ink)
                                Text(summary(garden, c, year), fontSize = g.fsS, color = g.muted)
                            }
                            Icon(GardenIcons.Next, contentDescription = null, tint = g.muted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun verb(type: Char) = when (type) { 'S' -> "Start"; 'P' -> "Plant"; else -> "Pick" }

private fun summary(garden: Garden, c: Crop, year: Int): String =
    c.windows.distinctBy { it.type }.joinToString(" · ") { w ->
        "${verb(w.type)} ${garden.date(w.start, year).short()}"
    }

private val MONTH_WORDS = mapOf(
    "jan" to "January", "feb" to "February", "mar" to "March", "apr" to "April", "may" to "May", "jun" to "June",
    "jul" to "July", "aug" to "August", "sep" to "September", "oct" to "October", "nov" to "November", "dec" to "December",
)
private val COUNT_WORDS = mapOf(
    "summer" to "summer", "spring" to "spring", "fall" to "fall", "summerInGround" to "in the ground",
    "summerRB1" to "in raised bed 1", "summerW" to "west bed", "summerE" to "east bed",
)

fun plantsText(c: Crop): Pair<String, String>? {
    val counts = c.counts
    counts["total"]?.let { return it.toString() to "" }
    counts["plants"]?.let { return it.toString() to "" }
    val known = counts.filterKeys { it in COUNT_WORDS }
    if (known.isEmpty()) return null
    if (known.size == 1) return known.values.first().toString() to ""
    return known.values.joinToString(" + ") to Garden.listText(known.keys.map { COUNT_WORDS.getValue(it) })
}

fun seedText(c: Crop): String? {
    val s = c.seedCounts.filterKeys { it in MONTH_WORDS }
    if (s.isEmpty()) return null
    if (s.size == 1) return "Start ${s.values.first()} seeds for spares"
    return "Start " + Garden.listText(s.map { (k, v) -> "$v in ${MONTH_WORDS.getValue(k)}" })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CropDetailScreen(garden: Garden, today: LocalDate, cropId: String, onBack: () -> Unit) {
    val g = LocalGarden.current
    val c = garden.plan.crop(cropId) ?: return
    val year = planYear(garden, today)
    val sub = buildList {
        if (c.group != null) add(garden.groupName(c.group))
        add(
            when {
                c.perennial -> "fruit"
                c.group != null -> "warm season"
                else -> "cool season"
            },
        )
    }.joinToString(" · ")
    val resolved = c.windows.map { garden.resolve(it, year) }
    val beds = garden.cropBeds(c.id, year)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenHeader(c.name, subtitle = null, onBack = onBack) }
        item { Text(sub.replaceFirstChar { it.uppercase() }, fontSize = g.fsS, color = g.muted, modifier = Modifier.padding(start = 4.dp)) }
        item {
            Column(Modifier.fillMaxWidth().card(g).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Timeline(garden, resolved, year)
                resolved.forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        Swatch(r.window.type, Modifier.padding(top = 4.dp))
                        val what = when (r.window.type) { 'S' -> "Start indoors"; 'P' -> "Plant out"; else -> "Pick" }
                        val dates = if (r.start == r.end) r.start.short() else "${r.start.short()} to ${r.end.short()}"
                        val rel = r.window.start.relative?.takeIf { r.window.start.anchor != Anchor.FIXED }?.let {
                            " (starts ${if (it.first().isDigit()) "about $it" else it})"
                        } ?: ""
                        Text(
                            "$what $dates$rel", fontSize = g.fsS, color = g.ink, lineHeight = g.fsS * 1.3f,
                        )
                    }
                }
                Text(
                    "Frost lines: last frost ${garden.lastFrost(year).short()}, first frost ${garden.firstFrost(year).short()}.",
                    fontSize = g.fsC, color = g.muted,
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val plants = plantsText(c)
                if (plants != null) Tile("Plants", plants.first, listOfNotNull(plants.second.ifBlank { null }, seedText(c)).joinToString(". "), Modifier.weight(1f))
                if (c.spacing.isNotBlank()) Tile("Spacing", c.spacing, null, Modifier.weight(1f), small = true)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val where = beds.ifEmpty { listOf(c.where) }
                Tile("Where in $year", where.joinToString("\n"), null, Modifier.weight(1f), highlight = true, small = true)
                if (c.group != null) {
                    val next = (1..2).mapNotNull { k -> garden.rowOf(c.group, year + k)?.let { "${year + k} ${Garden.ROW_NAMES[it]} row" } }
                    Tile("Next years", next.joinToString("\n"), null, Modifier.weight(1f), small = true)
                }
            }
        }
        if (c.companions.isNotEmpty()) {
            item { SectionLabel("Grow with") }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    c.companions.mapNotNull { garden.plan.crop(it) }.forEach { Pill(it.name) }
                }
            }
        }
        if (year <= garden.plan.rawRuleUntil.year && (c.rawRule || c.rawEaten && c.group == null && !c.perennial)) item {
            Text(garden.plan.rawRuleText, fontSize = g.fsS, color = g.muted)
        }
        item { SectionLabel("How to") }
        val steps = c.howTo.split(Regex("""(?<=[.!?])\s+""")).filter { it.isNotBlank() }
        steps.forEachIndexed { i, s ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${i + 1}.", fontSize = g.fsS, fontWeight = FontWeight.Bold, color = g.ink, modifier = Modifier.width(20.dp))
                    Text(s, fontSize = g.fsS, color = g.ink, lineHeight = g.fsS * 1.35f)
                }
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, caption: String?, modifier: Modifier, highlight: Boolean = false, small: Boolean = false) {
    val g = LocalGarden.current
    Column(
        modifier.clip(RoundedCornerShape(g.radius))
            .background(if (highlight) g.accentSoft else g.surface)
            .then(if (g.border > 0.dp) Modifier.border(g.border, g.line, RoundedCornerShape(g.radius)) else Modifier)
            .padding(12.dp),
    ) {
        Text(label, fontSize = g.fsC, color = if (highlight) g.onAccentSoft else g.muted)
        Text(
            value, fontSize = if (small) g.fsS else g.fsT * 1.2f, fontWeight = FontWeight.Bold,
            color = if (highlight) g.onAccentSoft else g.ink, lineHeight = (if (small) g.fsS else g.fsT) * 1.3f,
        )
        if (!caption.isNullOrBlank()) Text(caption, fontSize = g.fsC, color = if (highlight) g.onAccentSoft else g.muted)
    }
}

@Composable
private fun Swatch(type: Char, modifier: Modifier = Modifier) {
    val g = LocalGarden.current
    val shape = RoundedCornerShape(3.dp)
    val m = modifier.size(12.dp).clip(shape)
    when (type) {
        'S' -> Box(m.background(g.start).border(2.dp, g.startBorder, shape))
        'P' -> Box(m.background(g.plant))
        else -> Box(m.background(g.harvest))
    }
}

@Composable
private fun Timeline(garden: Garden, windows: List<ResolvedWindow>, year: Int) {
    val g = LocalGarden.current
    val days = YearMonth.of(year, 12).atEndOfMonth().dayOfYear.toFloat()
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(6.dp)).background(g.surface2)) {
            val w = maxWidth
            windows.forEach { r ->
                val from = (r.start.dayOfYear - 1) / days
                val width = (r.end.dayOfYear - r.start.dayOfYear + 1) / days
                val (bg, border) = when (r.window.type) {
                    'S' -> g.start to g.startBorder
                    'P' -> g.plant to g.plant
                    else -> g.harvest to g.harvest
                }
                Box(
                    Modifier.offset(x = w * from).width(w * width).fillMaxHeight().padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(4.dp)).background(bg).border(2.dp, border, RoundedCornerShape(4.dp)),
                )
            }
            for (d in listOf(garden.lastFrost(year), garden.firstFrost(year))) {
                Box(Modifier.offset(x = w * ((d.dayOfYear - 1) / days)).width(2.dp).fillMaxHeight().background(g.ink))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            "JFMAMJJASOND".forEach {
                Text(it.toString(), Modifier.weight(1f), fontSize = g.fsC, color = g.muted, textAlign = TextAlign.Center)
            }
        }
    }
}
