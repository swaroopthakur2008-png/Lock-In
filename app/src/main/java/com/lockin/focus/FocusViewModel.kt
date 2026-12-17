package com.lockin.focus

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lockin.data.FocusRepository
import com.lockin.data.UserSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class FocusUiState(
    val remainingMillis: Long = 0,
    val active: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val todayMinutes: Int = 0,
    val streak: Int = 0,
    val history: List<com.lockin.data.SessionRecord> = emptyList()
)

class FocusViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FocusRepository(application)
    private val mutableState = MutableStateFlow(FocusUiState())
    val state: StateFlow<FocusUiState> = mutableState.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                refresh()
            }
        }
    }

    fun startSession(minutes: Int) {
        require(SessionRules.isDurationAllowed(minutes)) { "Session duration must be from 1 to 240 minutes." }
        val now = System.currentTimeMillis()
        repository.startSession(now, now + minutes * 60_000L)
        refresh()
    }

    fun endSession() {
        repository.finishSession()
        refresh()
    }

    fun updateSettings(settings: UserSettings) {
        repository.updateSettings(settings)
        refresh()
    }

    fun refreshFromSystem() = refresh()

    private fun refresh() {
        val now = System.currentTimeMillis()
        var endAt = repository.activeEndTime()
        if (endAt > 0 && endAt <= now) {
            repository.finishSession(completedAt = endAt)
            endAt = 0
        }
        mutableState.value = FocusUiState(
            remainingMillis = (endAt - now).coerceAtLeast(0),
            active = endAt > now,
            settings = repository.settings(),
            todayMinutes = repository.dailyMinutes(now),
            streak = repository.currentStreak(now),
            history = repository.sessionRecords().takeLast(20).reversed()
        )
    }
}

fun formatRemaining(millis: Long): String {
    val seconds = (millis / 1_000L).coerceAtLeast(0)
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}
