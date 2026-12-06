package com.netgician.gardenplan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import java.time.LocalDate

fun defaultSeason(today: LocalDate): Season = when (today.monthValue) {
    in 1..5 -> Season.SPRING
    in 6..8 -> Season.SUMMER
    else -> Season.FALL
}

fun bedYears(garden: Garden, today: LocalDate): List<Int> {
    val first = maxOf(today.year, garden.plan.firstFall?.year ?: garden.plan.firstPlanYear)
    return listOf(first, first + 1, first + 2)
}

@Composable
fun BedsScreen(
    garden: Garden,
    today: LocalDate,
    onSettings: () -> Unit,
    initialYear: Int? = null,
    initialSeason: Season? = null,
    initialBed: String = "N-W",
) {
    val g = LocalGarden.current
    val years = bedYears(garden, today)
    var year by remember { mutableStateOf(initialYear ?: years.first()) }
    var season by remember { mutableStateOf(initialSeason ?: defaultSeason(today)) }
    var bed by remember { mutableStateOf(initialBed) }
    val inGround = garden.plan.beds.filter { it.kind == "inGround" }
    val trellis = garden.trellisBeds(year)
    val detail = garden.bedView(bed, year, season)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader("Beds", onSettings = onSettings) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceRow(years.map { it.toString() }, year.toString(), { year = it.toInt() })
                ChoiceRow(Season.entries.map { it.label }, season.label, { s -> season = Season.entries.first { it.label == s } })
            }
        }
        item {
            Column {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("N ↑", fontSize = g.fsC, fontWeight = FontWeight.Bold, color = g.ink)
                    Text("40 × 20 ft · tap a bed", fontSize = g.fsC, color = g.muted)
                }
                // East-west is to scale. North-south is stretched a little so each bed is at least 48 dp tall to tap.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val unit = maxWidth / 40f
                    val unitY = maxOf(unit, 13.dp)
                    Box(Modifier.fillMaxWidth().height(unitY * 20f).clip(RoundedCornerShape(8.dp)).background(g.path))
                    for (b in inGround) {
                        val v = garden.bedView(b.id, year, season)
                        val on = b.id == bed
                        val hasTrellis = b.id in trellis
                        val shape = RoundedCornerShape(4.dp)
                        Column(
                            Modifier.offset(x = unit * b.x, y = unitY * b.y).width(unit * b.w).height(unitY * b.h)
                                .clip(shape)
                                .background(if (on) g.accentSoft else g.bed)
                                .border(if (on) 3.dp else maxOf(1.dp, g.border), if (on) g.accent else g.line, shape)
                                .selectable(selected = on, onClick = { bed = b.id })
                                .semantics { contentDescription = "${v.title}: ${v.label}" },
                        ) {
                            Box(Modifier.fillMaxWidth().height(6.dp).background(if (hasTrellis) g.trellis else Color.Transparent))
                            Box(Modifier.fillMaxSize().padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    v.label, fontSize = g.fsC, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                    color = if (on) g.onAccentSoft else g.ink, lineHeight = g.fsC * 1.15f, maxLines = 2,
                                )
                            }
                        }
                    }
                    Box(
                        Modifier.offset(x = unit * 20f - 7.dp, y = unitY * 10f - 7.dp).size(14.dp).clip(CircleShape)
                            .background(g.accent).border(3.dp, g.bg, CircleShape)
                            .semantics { contentDescription = "Motion sprinkler" },
                    )
                }
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.width(18.dp).height(5.dp).clip(RoundedCornerShape(2.dp)).background(g.trellis))
                        Text("Trellis, north edge", fontSize = g.fsC, color = g.muted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(g.accent))
                        Text("Motion sprinkler", fontSize = g.fsC, color = g.muted)
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Raised beds, outside the garden (lidded)", fontSize = g.fsC, color = g.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (id in listOf("RB1", "RB2")) {
                        val v = garden.bedView(id, year, season)
                        val on = id == bed
                        val shape = RoundedCornerShape(6.dp)
                        Column(
                            Modifier.weight(1f).heightIn(min = 56.dp).clip(shape)
                                .background(if (on) g.accentSoft else g.surface)
                                .border(if (on) 3.dp else maxOf(1.dp, g.border), if (on) g.accent else g.line, shape)
                                .selectable(selected = on, onClick = { bed = id })
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(v.title, fontSize = g.fsC, fontWeight = FontWeight.Bold, color = (if (on) g.onAccentSoft else g.ink).copy(alpha = 0.85f))
                            Text(v.label, fontSize = g.fsC, fontWeight = FontWeight.Bold, color = if (on) g.onAccentSoft else g.ink)
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().card(g).padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(detail.title, fontSize = g.fsT, fontWeight = if (g.dark) FontWeight.Bold else FontWeight.Medium, color = g.ink)
                Text(detail.sub, fontSize = g.fsS, color = g.muted, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                detail.lines.forEach { l ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text("•", fontSize = g.fsS, color = g.ink, modifier = Modifier.width(16.dp))
                        Text(l, fontSize = g.fsS, color = g.ink, lineHeight = g.fsS * 1.35f)
                    }
                }
            }
        }
        item {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = g.ink)) { append(garden.rowsLine(year)) }
                    if (year >= garden.plan.firstPlanYear) append(" Each December every group moves one row south.")
                },
                fontSize = g.fsS, color = g.muted,
            )
        }
    }
}
