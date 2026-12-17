package com.lockin.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class SessionRecord(val timestamp: Long, val durationMinutes: Int)

data class UserSettings(
    val blockedPackages: Set<String> = emptySet(),
    val blockedDomains: Set<String> = emptySet(),
    val blockShorts: Boolean = false,
    val blockReels: Boolean = false,
    val strictMode: Boolean = false
)

class FocusRepository(context: Context) {
    private val preferences = context.getSharedPreferences("lock_in", Context.MODE_PRIVATE)

    fun settings() = UserSettings(
        blockedPackages = preferences.getStringSet(KEY_PACKAGES, emptySet())?.toSet().orEmpty(),
        blockedDomains = preferences.getStringSet(KEY_DOMAINS, emptySet())?.toSet().orEmpty(),
        blockShorts = preferences.getBoolean(KEY_SHORTS, false),
        blockReels = preferences.getBoolean(KEY_REELS, false),
        strictMode = preferences.getBoolean(KEY_STRICT, false)
    )

    fun updateSettings(settings: UserSettings) {
        preferences.edit()
            .putStringSet(KEY_PACKAGES, settings.blockedPackages)
            .putStringSet(KEY_DOMAINS, settings.blockedDomains)
            .putBoolean(KEY_SHORTS, settings.blockShorts)
            .putBoolean(KEY_REELS, settings.blockReels)
            .putBoolean(KEY_STRICT, settings.strictMode)
            .apply()
    }

    fun activeEndTime(): Long = preferences.getLong(KEY_END, 0L)
    fun activeStartedAt(): Long = preferences.getLong(KEY_STARTED, 0L)

    fun startSession(startedAt: Long, endAt: Long) {
        preferences.edit().putLong(KEY_STARTED, startedAt).putLong(KEY_END, endAt).apply()
    }

    fun finishSession(completedAt: Long? = null) {
        if (completedAt != null) {
            val records = sessionRecords().toMutableList()
            records += SessionRecord(completedAt, ((completedAt - activeStartedAt()) / 60_000L).toInt())
            val array = JSONArray()
            records.takeLast(200).forEach {
                array.put(JSONArray().put(it.timestamp).put(it.durationMinutes))
            }
            preferences.edit().putString(KEY_HISTORY, array.toString()).apply()
        }
        preferences.edit().remove(KEY_END).remove(KEY_STARTED).apply()
    }

    fun sessionRecords(): List<SessionRecord> {
        val source = preferences.getString(KEY_HISTORY, "[]") ?: "[]"
        return try {
            val array = JSONArray(source)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONArray(index) ?: return@mapNotNull null
                SessionRecord(item.optLong(0), item.optInt(1))
            }.sortedBy { it.timestamp }
        } catch (error: JSONException) {
            Log.e(TAG, "Stored session history is unreadable.", error)
            emptyList()
        }
    }

    fun dailyMinutes(now: Long = System.currentTimeMillis()): Int {
        val today = localDate(now)
        return sessionRecords().filter { localDate(it.timestamp) == today }.sumOf { it.durationMinutes }
    }

    fun currentStreak(now: Long = System.currentTimeMillis()): Int {
        val days = sessionRecords().map { localDate(it.timestamp) }.toSet()
        var date = localDate(now)
        if (date !in days) date = date.minusDays(1)
        var streak = 0
        while (date in days) {
            streak++
            date = date.minusDays(1)
        }
        return streak
    }

    private fun localDate(epochMillis: Long): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()

    companion object {
        const val KEY_END = "active_end"
        const val KEY_STARTED = "active_started"
        const val KEY_VPN_RUNNING = "vpn_running"
        private const val KEY_PACKAGES = "blocked_packages"
        private const val KEY_DOMAINS = "blocked_domains"
        private const val KEY_SHORTS = "block_shorts"
        private const val KEY_REELS = "block_reels"
        private const val KEY_STRICT = "strict_mode"
        private const val KEY_HISTORY = "session_history"
        private const val TAG = "LockInRepository"
    }
}
