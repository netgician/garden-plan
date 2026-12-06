package com.netgician.gardenplan

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** The plan from assets, parsed once per process. */
object PlanRepo {
    @Volatile private var cached: Plan? = null
    fun plan(context: Context): Plan = cached ?: synchronized(this) {
        cached ?: context.assets.open("plan.json").bufferedReader().use { Plan.parse(it.readText()) }.also { cached = it }
    }
}

/* Local reminders: one daily check at the user's reminder time, plus a Sunday evening summary. */
object Reminders {
    const val CH_JOBS = "garden_jobs"
    const val CH_WEEKLY = "garden_weekly"
    const val CH_UPDATES = "garden_updates"
    const val ACTION_DAILY = "com.netgician.gardenplan.DAILY"
    const val ACTION_WEEKLY = "com.netgician.gardenplan.WEEKLY"
    const val ACTION_DONE = "com.netgician.gardenplan.DONE"
    const val ACTION_SNOOZE = "com.netgician.gardenplan.SNOOZE"
    const val EXTRA_KEY = "key"
    private const val GROUP = "garden_jobs_group"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_JOBS, "Garden jobs", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Reminders on the day a garden job starts"
        })
        nm.createNotificationChannel(NotificationChannel(CH_WEEKLY, "Week-ahead summary", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Sunday evening list of the week's jobs"
        })
        nm.createNotificationChannel(NotificationChannel(CH_UPDATES, "App updates", NotificationManager.IMPORTANCE_LOW).apply {
            description = "When a new version of Garden Plan is ready"
        })
    }

    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun schedule(context: Context, settings: Settings, now: LocalDateTime = LocalDateTime.now()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val daily = pending(context, ACTION_DAILY, 1)
        val time = LocalTime.of(settings.reminderMinutes / 60, settings.reminderMinutes % 60)
        var next = now.toLocalDate().atTime(time)
        if (!next.isAfter(now)) next = next.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(next), daily)

        val weekly = pending(context, ACTION_WEEKLY, 2)
        if (settings.weeklySummary) {
            var sunday = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).atTime(18, 0)
            if (!sunday.isAfter(now)) sunday = sunday.plusWeeks(1)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(sunday), weekly)
        } else {
            am.cancel(weekly)
        }
    }

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun pending(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, code, Intent(context, AlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Jobs to remind about today: ones starting today, snoozed to today, or long ones closing in 3 days. */
    fun dueToday(garden: Garden, user: UserState, today: LocalDate): List<Occurrence> =
        jobsAround(garden, today).filter { j ->
            if (j.key in user.checked || !user.settings.allows(j.category)) return@filter false
            val snoozedTo = user.snoozed[j.key]
            when {
                snoozedTo != null -> snoozedTo == today
                j.on == today -> true
                // Ongoing activities (picking, canning) get one reminder, when they start.
                !j.ongoing && j.series == null && ChronoUnit.DAYS.between(j.on, j.end) >= 7 && j.end == today.plusDays(3) -> true
                else -> false
            }
        }

    fun postDue(context: Context, garden: Garden, user: UserState, today: LocalDate) {
        if (!canNotify(context)) return
        val due = dueToday(garden, user, today)
        val nm = NotificationManagerCompat.from(context)
        for (j in due) {
            val id = j.key.hashCode()
            val closing = j.on != today && user.snoozed[j.key] != today
            val title = if (closing) "${j.title} (by ${j.end.short()})" else j.title
            val body = (listOf(j.how) + j.steps.map { "• $it" }).filter { it.isNotBlank() }.joinToString("\n")
            val b = NotificationCompat.Builder(context, CH_JOBS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(body.lineSequence().firstOrNull().orEmpty())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .setGroup(GROUP)
            // "Ready to pick" notices and ongoing activities are not jobs, so there is nothing to mark done.
            if (j.checkable) {
                b.addAction(0, "Mark done", action(context, ACTION_DONE, j.key, id))
                b.addAction(0, "Remind me tomorrow", action(context, ACTION_SNOOZE, j.key, id + 1))
            }
            val n = b.build()
            try { nm.notify(id, n) } catch (e: SecurityException) { }
        }
        if (due.size > 1) {
            val summary = NotificationCompat.Builder(context, CH_JOBS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("${due.size} garden jobs today")
                .setStyle(NotificationCompat.InboxStyle().also { s -> due.forEach { s.addLine(it.title) } })
                .setContentIntent(openApp(context))
                .setGroup(GROUP).setGroupSummary(true).setAutoCancel(true)
                .build()
            try { nm.notify(GROUP.hashCode(), summary) } catch (e: SecurityException) { }
        }
    }

    fun postWeekly(context: Context, garden: Garden, user: UserState, today: LocalDate) {
        if (!canNotify(context) || !user.settings.weeklySummary) return
        val end = today.plusDays(7)
        val jobs = nextOfEachSeries(jobsAround(garden, today), user.checked, today)
            .filter { it.checkable && it.key !in user.checked && it.on > today && it.on <= end }
        if (jobs.isEmpty()) return
        val lines = jobs.map { "${it.on.format(WEEKDAY_NUM)}: ${it.title}" }
        val n = NotificationCompat.Builder(context, CH_WEEKLY)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("This week: ${jobs.size} ${if (jobs.size == 1) "job" else "jobs"}")
            .setContentText(lines.first())
            .setStyle(NotificationCompat.InboxStyle().also { s -> lines.take(7).forEach(s::addLine) })
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(7001, n) } catch (e: SecurityException) { }
    }

    fun postUpdate(context: Context, tag: String) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CH_UPDATES)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Garden Plan ${tag.removePrefix("v")} is ready")
            .setContentText("Open Settings in the app to install it.")
            .setContentIntent(openApp(context, settings = true))
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(7002, n) } catch (e: SecurityException) { }
    }

    fun openApp(context: Context, settings: Boolean = false): PendingIntent =
        PendingIntent.getActivity(
            context, if (settings) 11 else 10,
            Intent(context, MainActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_SETTINGS, settings),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun action(context: Context, action: String, key: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, code,
            Intent(context, ActionReceiver::class.java).setAction(action).putExtra(EXTRA_KEY, key),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val store = Store(context)
                val user = store.current()
                val garden = Garden(PlanRepo.plan(context), user.settings.frost)
                val today = LocalDate.now()
                when (intent.action) {
                    Reminders.ACTION_DAILY -> Reminders.postDue(context, garden, user, today)
                    Reminders.ACTION_WEEKLY -> Reminders.postWeekly(context, garden, user, today)
                }
                Reminders.schedule(context, user.settings)
            } finally {
                result.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                Reminders.schedule(context, Store(context).current().settings)
            } finally {
                result.finish()
            }
        }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(Reminders.EXTRA_KEY) ?: return
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val store = Store(context)
                when (intent.action) {
                    Reminders.ACTION_DONE -> store.setChecked(key, true)
                    Reminders.ACTION_SNOOZE -> store.snooze(key, LocalDate.now().plusDays(1))
                }
                NotificationManagerCompat.from(context).cancel(key.hashCode())
            } finally {
                result.finish()
            }
        }
    }
}
