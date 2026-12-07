package com.netgician.gardenplan

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_SETTINGS = "open_settings"
    }

    private val openSettings = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Reminders.createChannels(this)
        openSettings.value = intent?.getBooleanExtra(EXTRA_SETTINGS, false) == true
        val store = Store(this)
        lifecycleScope.launch {
            val user = store.current()
            Reminders.schedule(this@MainActivity, user.settings)
            // After an update is installed, the saved "update available" notice is stale: clear it.
            if (user.update != null && Updater.stillNewer(user.update, BuildConfig.VERSION_CODE) == null) {
                store.saveUpdateCheck(user.lastUpdateCheck, null)
            }
            // Quiet background update check, at most once a day.
            if (System.currentTimeMillis() - user.lastUpdateCheck > 24 * 3600 * 1000L) {
                runCatching { Updater.check(BuildConfig.VERSION_CODE) }.onSuccess { found ->
                    store.saveUpdateCheck(System.currentTimeMillis(), found)
                    if (found != null && found.tag != user.update?.tag) Reminders.postUpdate(this@MainActivity, found.tag)
                }
            }
        }
        setContent {
            GardenTheme {
                val wantSettings by openSettings.collectAsStateWithLifecycle()
                GardenApp(store, wantSettings) { openSettings.value = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SETTINGS, false)) openSettings.value = true
    }
}

@Composable
fun GardenApp(store: Store, openSettingsRequest: Boolean, onSettingsOpened: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by store.state.collectAsStateWithLifecycle(initialValue = null)
    var today by remember { mutableStateOf(LocalDate.now()) }
    var notificationsAllowed by remember { mutableStateOf(Reminders.canNotify(context)) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        notificationsAllowed = Reminders.canNotify(context)
        onPauseOrDispose { }
    }
    val g = LocalGarden.current
    val plan = remember { PlanRepo.plan(context) }
    val u = user ?: run { Box(Modifier.fillMaxSize().background(g.bg)); return }
    val garden = remember(plan, u.settings.frost) { Garden(plan, u.settings.frost) }

    var tab by remember { mutableStateOf(Tab.WEEK) }
    var showSettings by remember { mutableStateOf(false) }
    var cropId by remember { mutableStateOf<String?>(null) }
    var update by remember { mutableStateOf(UpdateUi(BuildConfig.VERSION_NAME, checkedText(u.lastUpdateCheck))) }
    LaunchedEffect(openSettingsRequest) { if (openSettingsRequest) { showSettings = true; onSettingsOpened() } }
    LaunchedEffect(u.update, u.lastUpdateCheck) {
        update = update.copy(available = Updater.stillNewer(u.update, BuildConfig.VERSION_CODE), status = if (update.busy) update.status else checkedText(u.lastUpdateCheck))
    }

    // First launch: one line of explanation, then the system permission prompt.
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsAllowed = Reminders.canNotify(context)
    }
    if (!u.askedNotifications && !notificationsAllowed) {
        AlertDialog(
            onDismissRequest = { scope.launch { store.markAskedNotifications() } },
            containerColor = g.surface,
            title = { Text("Reminders", color = g.ink) },
            text = { Text("Garden Plan reminds you on the morning each garden job starts. Allow notifications?", color = g.ink) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { store.markAskedNotifications() }
                    askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Allow", color = g.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { scope.launch { store.markAskedNotifications() } }) { Text("Not now", color = g.ink) } },
        )
    }

    // Every check-off can be undone from the snackbar, so a slip with gloves on costs nothing.
    val snackbar = remember { SnackbarHostState() }
    val toggle: (String) -> Unit = { key ->
        val wasDone = key in u.checked
        scope.launch {
            store.setChecked(key, !wasDone)
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(
                if (wasDone) "Marked not done" else "Marked done",
                actionLabel = "Undo", withDismissAction = false, duration = SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) store.setChecked(key, wasDone)
        }
    }
    val openSettings = { showSettings = true }

    BackHandler(enabled = showSettings || cropId != null) {
        if (showSettings) showSettings = false else cropId = null
    }

    Column(Modifier.fillMaxSize().background(g.bg)) {
        Box(Modifier.weight(1f).statusBarsPadding()) {
            when {
                showSettings -> SettingsScreen(
                    settings = u.settings,
                    update = update,
                    notificationsAllowed = notificationsAllowed,
                    onChange = { s ->
                        scope.launch {
                            store.saveSettings(s)
                            Reminders.schedule(context, s)
                        }
                    },
                    onCheckUpdate = {
                        scope.launch {
                            update = update.copy(busy = true, status = "checking")
                            update = try {
                                val found = Updater.check(BuildConfig.VERSION_CODE)
                                store.saveUpdateCheck(System.currentTimeMillis(), found)
                                update.copy(busy = false, available = found, status = if (found == null) "up to date" else "update found")
                            } catch (e: Exception) {
                                update.copy(busy = false, status = "couldn't reach GitHub, try again later")
                            }
                        }
                    },
                    onInstall = {
                        val info = update.available
                        if (info != null) {
                            if (!Updater.canInstall(context)) {
                                Toast.makeText(context, "Allow Garden Plan to install updates, then tap Install again.", Toast.LENGTH_LONG).show()
                                Updater.openInstallPermission(context)
                            } else scope.launch {
                                update = update.copy(busy = true, progress = 0f, status = "downloading")
                                try {
                                    val apk = Updater.download(context, info.apkUrl) { p -> update = update.copy(progress = p) }
                                    update = update.copy(status = "installing")
                                    Updater.install(context, apk)
                                    update = update.copy(busy = false, progress = null, status = "follow the prompt to finish")
                                } catch (e: Exception) {
                                    update = update.copy(busy = false, progress = null, status = "download failed, try again")
                                }
                            }
                        }
                    },
                    onOpenNotificationSettings = {
                        context.startActivity(
                            Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    onBack = { showSettings = false },
                )
                cropId != null -> CropDetailScreen(garden, today, cropId!!) { cropId = null }
                else -> when (tab) {
                    Tab.WEEK -> WeekScreen(
                        garden, u, today, toggle, openSettings,
                        updateBanner = u.update?.let { "Version ${it.tag.removePrefix("v")} is ready to install" },
                        onUpdateBanner = openSettings,
                    )
                    Tab.CALENDAR -> CalendarScreen(garden, u, today, toggle, openSettings)
                    Tab.BEDS -> BedsScreen(garden, today, openSettings)
                    Tab.CROPS -> CropsScreen(garden, today, openSettings) { cropId = it }
                }
            }
        }
        SnackbarHost(snackbar) { data ->
            Snackbar(
                data, containerColor = g.ink, contentColor = g.bg, actionColor = if (g.dark) g.bg else g.accentSoft,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        if (!showSettings) BottomNav(tab) { tab = it; cropId = null }
    }
}

fun checkedText(at: Long): String =
    if (at <= 0L) "not checked yet"
    else "last checked " + Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().let { "${it.short()}, ${it.year}" }
