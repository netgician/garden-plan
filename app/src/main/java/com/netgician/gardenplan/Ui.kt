package com.netgician.gardenplan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/* Small shared building blocks for the five screens. */

enum class Tab(val label: String, val icon: ImageVector) {
    WEEK("This week", GardenIcons.Week),
    CALENDAR("Calendar", GardenIcons.Calendar),
    BEDS("Beds", GardenIcons.Beds),
    CROPS("Crops", GardenIcons.Crops),
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onSettings: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val g = LocalGarden.current
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(GardenIcons.Back, contentDescription = "Back", tint = g.ink)
            }
        }
        Column(Modifier.weight(1f)) {
            if (subtitle != null) Text(subtitle, fontSize = g.fsS, color = g.muted)
            Text(
                title, fontSize = g.fsH, fontWeight = if (g.dark) FontWeight.Bold else FontWeight.Medium,
                color = g.ink, lineHeight = g.fsH * 1.2f, modifier = Modifier.semantics { heading() },
            )
        }
        if (onSettings != null) {
            IconButton(onClick = onSettings, modifier = Modifier.size(48.dp)) {
                Icon(GardenIcons.Settings, contentDescription = "Settings", tint = g.ink)
            }
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val g = LocalGarden.current
    Text(
        text.uppercase(), fontSize = g.fsS, fontWeight = FontWeight.Bold, letterSpacing = 0.84.sp,
        color = g.muted, modifier = modifier.padding(top = 10.dp, bottom = 2.dp).semantics { heading() },
    )
}

@Composable
fun Banner(text: String, icon: ImageVector = GardenIcons.Sun) {
    val g = LocalGarden.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(g.radius)).background(g.banner)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = g.onBanner, modifier = Modifier.size(20.dp))
        Text(text, fontSize = g.fsS, fontWeight = FontWeight.SemiBold, color = g.onBanner)
    }
}

/** 28-dp checkbox from the mockup; the whole row is the touch target. */
@Composable
fun BigCheck(checked: Boolean) {
    val g = LocalGarden.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(28.dp).clip(shape)
            .background(if (checked) g.accent else g.surface)
            .border(2.dp, if (checked) g.accent else g.muted, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(GardenIcons.Check, contentDescription = null, tint = g.onAccent, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun Pill(text: String) {
    val g = LocalGarden.current
    Text(
        text, fontSize = g.fsC, fontWeight = FontWeight.SemiBold, color = g.onAccentSoft,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(g.accentSoft).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

fun Modifier.card(g: GardenColors, radius: Dp = g.radius): Modifier =
    this.clip(RoundedCornerShape(radius)).background(g.surface)
        .then(if (g.border > 0.dp) Modifier.border(g.border, g.line, RoundedCornerShape(radius)) else Modifier)

/**
 * One job row: big checkbox, title, one-line how, optional chips and a date on the right.
 * The whole row is the tap target. Rows inside a grouped card are inset 4 dp so neighbouring
 * targets stay 8 dp apart and each target sits centered on its visible row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobRow(
    job: Occurrence,
    checked: Boolean,
    onToggle: () -> Unit,
    dayLabel: String? = null,
    showChips: Boolean = false,
    inset: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val g = LocalGarden.current
    Row(
        modifier.fillMaxWidth()
            .then(if (inset) Modifier.padding(4.dp).clip(RoundedCornerShape(12.dp)) else Modifier)
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(if (inset) 10.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BigCheck(checked)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    job.title, fontSize = g.fsT, fontWeight = FontWeight.Bold, lineHeight = g.fsT * 1.3f,
                    color = if (checked) g.muted else g.ink, modifier = Modifier.weight(1f),
                )
                if (dayLabel != null) Text(dayLabel, fontSize = g.fsS, fontWeight = FontWeight.SemiBold, color = g.muted)
            }
            if (job.how.isNotBlank()) ExpandableText(job.how, key = job.key + "/how")
            if (job.steps.isNotEmpty()) Steps(job)
            job.note?.let { ExpandableText(it, key = job.key + "/note", small = true) }
            if (showChips && job.chips.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) { job.chips.forEach { Pill(it) } }
            }
        }
    }
}

/**
 * Text cut to [maxLines] lines, with a "Show more" / "Show less" link when it doesn't fit.
 * The link is its own 48-dp target, so tapping it never toggles the card around it.
 */
@Composable
fun ExpandableText(text: String, key: String, maxLines: Int = 3, small: Boolean = false) {
    val g = LocalGarden.current
    var expanded by remember(key) { mutableStateOf(false) }
    var cut by remember(key) { mutableStateOf(false) }
    val size = if (small) g.fsC else g.fsS
    Column {
        Text(
            text, fontSize = size, color = g.muted, lineHeight = size * 1.35f,
            maxLines = if (expanded) Int.MAX_VALUE else maxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) cut = it.hasVisualOverflow },
        )
        if (cut || expanded) {
            Box(
                Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClickLabel = if (expanded) "Show less" else "Show more") { expanded = !expanded }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(if (expanded) "Show less" else "Show more", fontSize = g.fsS, fontWeight = FontWeight.Bold, color = g.accent)
            }
        }
    }
}

/** Something that goes on all window long (picking, canning): no checkbox, its how-line folded to one line. */
@Composable
fun OngoingRow(job: Occurrence, modifier: Modifier = Modifier) {
    val g = LocalGarden.current
    Row(
        modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Icon(GardenIcons.Leaf, contentDescription = null, tint = g.accent, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(job.title, fontSize = g.fsT, fontWeight = FontWeight.Bold, lineHeight = g.fsT * 1.3f, color = g.ink,
                    modifier = Modifier.weight(1f))
                Text("Until ${job.end.short()}", fontSize = g.fsS, fontWeight = FontWeight.SemiBold, color = g.muted)
            }
            if (job.how.isNotBlank()) ExpandableText(job.how, key = job.key + "/how", maxLines = 1)
        }
    }
}

/** A session's steps as bullets: the first two, then "Show all N steps" (its own 48-dp target). */
@Composable
private fun Steps(job: Occurrence) {
    val g = LocalGarden.current
    var all by remember(job.key) { mutableStateOf(false) }
    val shown = if (all || job.steps.size <= 2) job.steps else job.steps.take(2)
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        shown.forEach { step ->
            Row {
                Text("•", fontSize = g.fsS, color = g.muted, modifier = Modifier.width(14.dp))
                Text(step, fontSize = g.fsS, color = g.muted, lineHeight = g.fsS * 1.35f)
            }
        }
        if (job.steps.size > 2) {
            Box(
                Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = { all = !all })
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    if (all) "Show fewer steps" else "Show all ${job.steps.size} steps",
                    fontSize = g.fsS, fontWeight = FontWeight.Bold, color = g.accent,
                )
            }
        }
    }
}

@Composable
fun JobGroup(content: @Composable () -> Unit) {
    val g = LocalGarden.current
    Column(Modifier.fillMaxWidth().card(g)) { content() }
}

@Composable
fun Divider() {
    val g = LocalGarden.current
    HorizontalDivider(thickness = maxOf(1.dp, g.border), color = g.line)
}

/** A row of choices (years, seasons). Each is a 48-dp pill with 8 dp between pills. */
@Composable
fun ChoiceRow(options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val g = LocalGarden.current
    val shape = RoundedCornerShape(24.dp)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).height(48.dp).clip(shape)
                    .background(if (on) g.accent else g.surface)
                    .border(1.5.dp, if (on) g.accent else g.line, shape)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(o) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(o, fontSize = g.fsS, fontWeight = FontWeight.Bold, color = if (on) g.onAccent else g.ink, maxLines = 1)
            }
        }
    }
}

@Composable
fun BottomNav(selected: Tab, onSelect: (Tab) -> Unit) {
    val g = LocalGarden.current
    Column(Modifier.fillMaxWidth().background(g.nav)) {
        if (g.border > 0.dp) HorizontalDivider(thickness = g.border, color = g.line)
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Tab.entries.forEach { t ->
                val on = t == selected
                Column(
                    Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(t) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Box(
                        Modifier.width(60.dp).height(32.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (on) g.navOn else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(t.icon, contentDescription = null, tint = if (on) g.ink else g.muted, modifier = Modifier.size(22.dp))
                    }
                    Text(
                        t.label, fontSize = g.fsN, color = if (on) g.ink else g.muted,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * A tappable row inside a grouped card. Inset 4 dp so neighbouring rows' targets stay 8 dp apart.
 * Pass [toggle] for an on/off row: the whole row flips it and the switch is just the indicator.
 */
@Composable
fun SettingsRow(
    title: String,
    value: String? = null,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    toggle: Boolean? = null,
) {
    val g = LocalGarden.current
    val target = when {
        toggle != null && onClick != null -> Modifier.toggleable(value = toggle, role = Role.Switch, onValueChange = { onClick() })
        onClick != null -> Modifier.clickable(role = Role.Button, onClick = onClick)
        else -> Modifier
    }
    Row(
        Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(12.dp))
            .then(target)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = g.fs, color = g.ink)
            if (detail != null) Text(detail, fontSize = g.fsC, color = g.muted)
        }
        if (value != null) Text(value, fontSize = g.fs, fontWeight = FontWeight.SemiBold, color = g.ink)
        if (toggle != null) {
            Switch(
                checked = toggle, onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = g.accent, checkedThumbColor = g.onAccent, checkedBorderColor = g.accent,
                    uncheckedTrackColor = g.surface2, uncheckedBorderColor = g.muted, uncheckedThumbColor = g.muted,
                ),
            )
        } else if (onClick != null) {
            Icon(GardenIcons.Next, contentDescription = null, tint = g.muted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun WidthCap(content: @Composable () -> Unit) = Box(Modifier.widthIn(max = 640.dp)) { content() }

val LONG_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US)
val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
val WEEKDAY_NUM: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d", Locale.US)

fun LocalDate.short(): String = Garden.fmt(this)
