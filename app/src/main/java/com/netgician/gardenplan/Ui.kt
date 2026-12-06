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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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

/** One job row: big checkbox, title, one-line how, optional chips and a date on the right. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobRow(
    job: Occurrence,
    checked: Boolean,
    onToggle: () -> Unit,
    dayLabel: String? = null,
    showChips: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val g = LocalGarden.current
    Row(
        modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(14.dp),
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
            if (job.how.isNotBlank()) Text(job.how, fontSize = g.fsS, color = g.muted, lineHeight = g.fsS * 1.35f)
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

/** Rounded segmented buttons (years, seasons). */
@Composable
fun Segments(options: List<String>, selected: String, onSelect: (String) -> Unit, itemWidth: Dp, modifier: Modifier = Modifier) {
    val g = LocalGarden.current
    val shape = RoundedCornerShape(24.dp)
    Row(modifier.clip(shape).border(1.5.dp, g.line, shape)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.width(itemWidth).height(46.dp)
                    .background(if (on) g.accent else g.surface)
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
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
            Tab.entries.forEach { t ->
                val on = t == selected
                Column(
                    Modifier.weight(1f).heightIn(min = 56.dp)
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

@Composable
fun SettingsRow(title: String, value: String? = null, detail: String? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val g = LocalGarden.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = g.fs, color = g.ink)
            if (detail != null) Text(detail, fontSize = g.fsC, color = g.muted)
        }
        if (value != null) Text(value, fontSize = g.fs, fontWeight = FontWeight.SemiBold, color = g.ink)
        if (onClick != null && trailing == null) Icon(GardenIcons.Next, contentDescription = null, tint = g.muted, modifier = Modifier.size(20.dp))
        trailing?.invoke()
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
