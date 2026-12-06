package com.netgician.gardenplan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class UpdateUi(
    val versionName: String,
    val status: String,
    val available: UpdateInfo? = null,
    val progress: Float? = null,
    val busy: Boolean = false,
)

private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

fun timeText(minutes: Int): String = LocalTime.of(minutes / 60, minutes % 60).format(TIME)

fun mdText(md: MonthDay): String = md.month.getDisplayName(TextStyle.SHORT, Locale.US) + " " + md.dayOfMonth

@Composable
fun SettingsScreen(
    settings: Settings,
    update: UpdateUi,
    notificationsAllowed: Boolean,
    onChange: (Settings) -> Unit,
    onCheckUpdate: () -> Unit,
    onInstall: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val g = LocalGarden.current
    var editing by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ScreenHeader("Settings", onBack = onBack) }
        item { SectionLabel("Frost dates") }
        item {
            JobGroup {
                SettingsRow("Last spring frost", value = mdText(settings.lastFrost), onClick = { editing = "last" })
                Divider()
                SettingsRow("First fall frost", value = mdText(settings.firstFrost), onClick = { editing = "first" })
            }
        }
        item { Text("Every date in the plan moves with these.", fontSize = g.fsC, color = g.muted, modifier = Modifier.padding(horizontal = 4.dp)) }

        item { SectionLabel("Reminders") }
        if (!notificationsAllowed) item {
            Column(Modifier.fillMaxWidth().card(g)) {
                SettingsRow("Notifications are off", detail = "Turn them on so reminders can reach you.", onClick = onOpenNotificationSettings)
            }
        }
        item {
            JobGroup {
                SettingsRow("Reminder time", value = timeText(settings.reminderMinutes), onClick = { editing = "time" })
                Divider()
                ToggleRow("Start seeds indoors", null, settings.notifySeeds) { onChange(settings.copy(notifySeeds = it)) }
                Divider()
                ToggleRow("Plant outside", null, settings.notifyPlant) { onChange(settings.copy(notifyPlant = it)) }
                Divider()
                ToggleRow("Harvest", null, settings.notifyHarvest) { onChange(settings.copy(notifyHarvest = it)) }
                Divider()
                ToggleRow("Garden upkeep", "Trellis moves, sprinkler on and off, soil test, cat-proofing", settings.notifyUpkeep) {
                    onChange(settings.copy(notifyUpkeep = it))
                }
                Divider()
                ToggleRow("Sunday week-ahead summary", null, settings.weeklySummary) { onChange(settings.copy(weeklySummary = it)) }
            }
        }

        item { SectionLabel("Updates") }
        item {
            Column(Modifier.fillMaxWidth().card(g).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val avail = update.available
                if (avail != null) {
                    Text("Version ${avail.tag.removePrefix("v")} is ready to install.", fontSize = g.fs, fontWeight = FontWeight.Bold, color = g.ink)
                    Button(
                        onClick = onInstall, enabled = !update.busy, modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = g.accent, contentColor = g.onAccent),
                    ) { Text("Install update", fontSize = g.fs, fontWeight = FontWeight.Bold) }
                } else {
                    Button(
                        onClick = onCheckUpdate, enabled = !update.busy, modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = g.accent, contentColor = g.onAccent),
                    ) { Text(if (update.busy) "Checking…" else "Check for updates", fontSize = g.fs, fontWeight = FontWeight.Bold) }
                }
                update.progress?.let { p ->
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = g.accent, trackColor = g.surface2)
                }
                Text(
                    "Version ${update.versionName} · ${update.status}. New versions come from GitHub Releases (netgician/garden-plan) and install with one tap.",
                    fontSize = g.fsC, color = g.muted,
                )
            }
        }
        item {
            Text("Your plan and checkmarks stay on this phone.", fontSize = g.fsS, color = g.muted,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center)
        }
    }

    when (editing) {
        "last" -> FrostDialog("Last spring frost", settings.lastFrost, { editing = null }) { onChange(settings.copy(lastFrost = it)); editing = null }
        "first" -> FrostDialog("First fall frost", settings.firstFrost, { editing = null }) { onChange(settings.copy(firstFrost = it)); editing = null }
        "time" -> TimeDialog(settings.reminderMinutes, { editing = null }) { onChange(settings.copy(reminderMinutes = it)); editing = null }
    }
}

@Composable
private fun ToggleRow(title: String, detail: String?, on: Boolean, onSet: (Boolean) -> Unit) {
    val g = LocalGarden.current
    SettingsRow(title, detail = detail, onClick = { onSet(!on) }) {
        Switch(
            checked = on, onCheckedChange = onSet,
            colors = SwitchDefaults.colors(
                checkedTrackColor = g.accent, checkedThumbColor = g.onAccent,
                uncheckedTrackColor = g.surface2, uncheckedBorderColor = g.muted, uncheckedThumbColor = g.muted,
            ),
        )
    }
}

@Composable
private fun FrostDialog(title: String, value: MonthDay, onDismiss: () -> Unit, onSave: (MonthDay) -> Unit) {
    val g = LocalGarden.current
    var md by remember { mutableStateOf(value) }
    fun shiftDays(n: Long) { md = MonthDay.from(md.atYear(2027).plusDays(n)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = g.surface,
        title = { Text(title, color = g.ink) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(mdText(md), fontSize = g.fsH, fontWeight = FontWeight.Bold, color = g.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepButton("−1 week") { shiftDays(-7) }
                    StepButton("−1 day") { shiftDays(-1) }
                    StepButton("+1 day") { shiftDays(1) }
                    StepButton("+1 week") { shiftDays(7) }
                }
                Text("Your county extension office lists average frost dates.", fontSize = g.fsC, color = g.muted, textAlign = TextAlign.Center)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(md) }) { Text("Save", color = g.accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = g.ink) } },
    )
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val g = LocalGarden.current
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.height(48.dp)) {
        Text(label, fontSize = g.fsC, color = g.ink)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(minutes: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val g = LocalGarden.current
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = g.surface,
        title = { Text("Reminder time", color = g.ink) },
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    selectorColor = g.accent, clockDialColor = g.surface2,
                    timeSelectorSelectedContainerColor = g.accentSoft, timeSelectorSelectedContentColor = g.onAccentSoft,
                    periodSelectorSelectedContainerColor = g.accentSoft, periodSelectorSelectedContentColor = g.onAccentSoft,
                ),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(state.hour * 60 + state.minute) }) { Text("Save", color = g.accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = g.ink) } },
    )
}

/** Stand-in for the lock-screen reminder, used in screenshot checks. */
@Composable
fun NotificationPreview(title: String, body: String, time: String) {
    val g = LocalGarden.current
    Column(Modifier.fillMaxWidth().card(g).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.Icon(GardenIcons.Leaf, contentDescription = null, tint = g.accent, modifier = Modifier.size(18.dp))
            Text("Garden Plan · $time", fontSize = g.fsC, color = g.muted)
        }
        Text(title, fontSize = g.fsT, fontWeight = FontWeight.Bold, color = g.ink)
        Text(body, fontSize = g.fsS, color = g.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Mark done", fontSize = g.fsS, fontWeight = FontWeight.Bold, color = g.accent)
            Text("Remind me tomorrow", fontSize = g.fsS, fontWeight = FontWeight.Bold, color = g.accent)
        }
    }
}

