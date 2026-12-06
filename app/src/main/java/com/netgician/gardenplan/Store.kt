package com.netgician.gardenplan

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.MonthDay

/* Everything the user changes lives here, on the phone only. */

data class Settings(
    val lastFrost: MonthDay = MonthDay.of(4, 1),
    val firstFrost: MonthDay = MonthDay.of(11, 5),
    val reminderMinutes: Int = 7 * 60,
    val notifySeeds: Boolean = true,
    val notifyPlant: Boolean = true,
    val notifyHarvest: Boolean = true,
    val notifyUpkeep: Boolean = true,
    val weeklySummary: Boolean = true,
) {
    val frost: Frost get() = Frost(lastFrost, firstFrost)

    fun allows(c: Category): Boolean = when (c) {
        Category.SEEDS -> notifySeeds
        Category.PLANT -> notifyPlant
        Category.HARVEST -> notifyHarvest
        Category.UPKEEP -> notifyUpkeep
    }
}

data class UpdateInfo(val tag: String, val versionCode: Int, val apkUrl: String)

data class UserState(
    val settings: Settings = Settings(),
    val checked: Set<String> = emptySet(),
    val snoozed: Map<String, LocalDate> = emptyMap(),
    val lastUpdateCheck: Long = 0L,
    val update: UpdateInfo? = null,
    val askedNotifications: Boolean = false,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "garden")

class Store(private val context: Context) {
    private object K {
        val lastFrost = stringPreferencesKey("last_frost")
        val firstFrost = stringPreferencesKey("first_frost")
        val reminder = intPreferencesKey("reminder_minutes")
        val seeds = booleanPreferencesKey("notify_seeds")
        val plant = booleanPreferencesKey("notify_plant")
        val harvest = booleanPreferencesKey("notify_harvest")
        val upkeep = booleanPreferencesKey("notify_upkeep")
        val weekly = booleanPreferencesKey("weekly_summary")
        val checked = stringSetPreferencesKey("checked")
        val snoozed = stringSetPreferencesKey("snoozed")
        val lastCheck = longPreferencesKey("last_update_check")
        val updTag = stringPreferencesKey("update_tag")
        val updCode = intPreferencesKey("update_code")
        val updUrl = stringPreferencesKey("update_url")
        val asked = booleanPreferencesKey("asked_notifications")
    }

    val state: Flow<UserState> = context.dataStore.data.map { p ->
        val d = Settings()
        UserState(
            settings = Settings(
                lastFrost = p[K.lastFrost]?.let { runCatching { Plan.md(it) }.getOrNull() } ?: d.lastFrost,
                firstFrost = p[K.firstFrost]?.let { runCatching { Plan.md(it) }.getOrNull() } ?: d.firstFrost,
                reminderMinutes = p[K.reminder] ?: d.reminderMinutes,
                notifySeeds = p[K.seeds] ?: true,
                notifyPlant = p[K.plant] ?: true,
                notifyHarvest = p[K.harvest] ?: true,
                notifyUpkeep = p[K.upkeep] ?: true,
                weeklySummary = p[K.weekly] ?: true,
            ),
            checked = p[K.checked] ?: emptySet(),
            snoozed = (p[K.snoozed] ?: emptySet()).mapNotNull { s ->
                val i = s.lastIndexOf('|')
                if (i < 0) null else runCatching { s.substring(0, i) to LocalDate.parse(s.substring(i + 1)) }.getOrNull()
            }.toMap(),
            lastUpdateCheck = p[K.lastCheck] ?: 0L,
            update = p[K.updTag]?.let { tag ->
                val url = p[K.updUrl] ?: return@let null
                UpdateInfo(tag, p[K.updCode] ?: 0, url)
            },
            askedNotifications = p[K.asked] ?: false,
        )
    }

    suspend fun current(): UserState = state.first()

    suspend fun setChecked(key: String, done: Boolean) {
        context.dataStore.edit { p ->
            val set = (p[K.checked] ?: emptySet()).toMutableSet()
            if (done) set += key else set -= key
            p[K.checked] = set
        }
    }

    suspend fun toggle(key: String) {
        context.dataStore.edit { p ->
            val set = (p[K.checked] ?: emptySet()).toMutableSet()
            if (!set.remove(key)) set += key
            p[K.checked] = set
        }
    }

    suspend fun snooze(key: String, until: LocalDate) {
        context.dataStore.edit { p ->
            val set = (p[K.snoozed] ?: emptySet()).filterNot { it.startsWith("$key|") }.toMutableSet()
            set += "$key|$until"
            // Forget snoozes older than a month.
            val cutoff = LocalDate.now().minusDays(31)
            p[K.snoozed] = set.filter { s ->
                runCatching { LocalDate.parse(s.substringAfterLast('|')) >= cutoff }.getOrDefault(false)
            }.toSet()
        }
    }

    suspend fun saveSettings(s: Settings) {
        context.dataStore.edit { p ->
            p[K.lastFrost] = "%02d-%02d".format(s.lastFrost.monthValue, s.lastFrost.dayOfMonth)
            p[K.firstFrost] = "%02d-%02d".format(s.firstFrost.monthValue, s.firstFrost.dayOfMonth)
            p[K.reminder] = s.reminderMinutes
            p[K.seeds] = s.notifySeeds
            p[K.plant] = s.notifyPlant
            p[K.harvest] = s.notifyHarvest
            p[K.upkeep] = s.notifyUpkeep
            p[K.weekly] = s.weeklySummary
        }
    }

    suspend fun saveUpdateCheck(at: Long, update: UpdateInfo?) {
        context.dataStore.edit { p ->
            p[K.lastCheck] = at
            if (update == null) {
                p.remove(K.updTag); p.remove(K.updCode); p.remove(K.updUrl)
            } else {
                p[K.updTag] = update.tag; p[K.updCode] = update.versionCode; p[K.updUrl] = update.apkUrl
            }
        }
    }

    suspend fun markAskedNotifications() {
        context.dataStore.edit { it[K.asked] = true }
    }
}
