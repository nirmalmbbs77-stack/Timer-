package com.example.ui.timer

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.TimerAlertPlayer
import com.example.data.TimerPreferencesStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimerViewModel(
    private val preferencesStore: TimerPreferencesStore,
    private val alertPlayer: TimerAlertPlayer,
    private val elapsedTimeProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallTimeProvider: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(TimerUiState())
    val uiState: StateFlow<TimerUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var endElapsedMillis: Long = 0L

    init {
        viewModelScope.launch {
            val prefs = preferencesStore.preferences.first()
            _uiState.update { state ->
                if (state.status == TimerStatus.IDLE) {
                    val safeDuration = prefs.lastDurationMillis.coerceAtLeast(0L)
                    state.copy(
                        configuredDurationMillis = safeDuration,
                        totalDurationMillis = safeDuration,
                        remainingMillis = safeDuration,
                        timerLabel = prefs.lastLabel,
                        soundEnabled = prefs.soundEnabled,
                        vibrationEnabled = prefs.vibrationEnabled
                    )
                } else {
                    state.copy(
                        soundEnabled = prefs.soundEnabled,
                        vibrationEnabled = prefs.vibrationEnabled
                    )
                }
            }
        }
    }

    fun selectPreset(durationMillis: Long) {
        stopTicker()
        alertPlayer.stopAlert()
        val safeDuration = durationMillis.coerceAtLeast(0L)
        _uiState.update {
            it.copy(
                status = TimerStatus.IDLE,
                configuredDurationMillis = safeDuration,
                totalDurationMillis = safeDuration,
                remainingMillis = safeDuration,
                estimatedEndTimeMillis = null
            )
        }
        viewModelScope.launch {
            preferencesStore.setLastDuration(safeDuration)
        }
    }

    fun adjustMinutes(deltaMinutes: Int) {
        val current = _uiState.value
        if (current.status != TimerStatus.IDLE) return
        val nextDuration = (current.configuredDurationMillis + deltaMinutes * 60_000L)
            .coerceIn(0L, 99 * 3600_000L + 59 * 60_000L + 59_000L)
        _uiState.update {
            it.copy(
                configuredDurationMillis = nextDuration,
                totalDurationMillis = nextDuration,
                remainingMillis = nextDuration
            )
        }
        viewModelScope.launch {
            preferencesStore.setLastDuration(nextDuration)
        }
    }

    fun start() {
        val state = _uiState.value
        if (state.status == TimerStatus.IDLE && state.configuredDurationMillis <= 0L) return
        val duration = if (state.status == TimerStatus.PAUSED) {
            state.remainingMillis
        } else {
            state.configuredDurationMillis
        }
        if (duration <= 0L) return

        alertPlayer.stopAlert()
        val nowElapsed = elapsedTimeProvider()
        val nowWall = wallTimeProvider()
        endElapsedMillis = nowElapsed + duration

        _uiState.update {
            it.copy(
                status = TimerStatus.RUNNING,
                totalDurationMillis = if (state.status == TimerStatus.PAUSED) it.totalDurationMillis else duration,
                remainingMillis = duration,
                estimatedEndTimeMillis = nowWall + duration,
                isKeypadOpen = false
            )
        }
        startTicker()
    }

    fun pause() {
        val state = _uiState.value
        if (state.status != TimerStatus.RUNNING) return
        stopTicker()
        val remaining = (endElapsedMillis - elapsedTimeProvider()).coerceAtLeast(0L)
        _uiState.update {
            it.copy(
                status = TimerStatus.PAUSED,
                remainingMillis = remaining,
                estimatedEndTimeMillis = null
            )
        }
    }

    fun resume() {
        val state = _uiState.value
        if (state.status != TimerStatus.PAUSED) return
        start()
    }

    fun reset() {
        stopTicker()
        alertPlayer.stopAlert()
        _uiState.update {
            it.copy(
                status = TimerStatus.IDLE,
                totalDurationMillis = it.configuredDurationMillis,
                remainingMillis = it.configuredDurationMillis,
                estimatedEndTimeMillis = null
            )
        }
    }

    fun dismissAlert() {
        stopTicker()
        alertPlayer.stopAlert()
        _uiState.update {
            it.copy(
                status = TimerStatus.IDLE,
                totalDurationMillis = it.configuredDurationMillis,
                remainingMillis = it.configuredDurationMillis,
                estimatedEndTimeMillis = null
            )
        }
    }

    fun restart() {
        stopTicker()
        alertPlayer.stopAlert()
        _uiState.update {
            it.copy(
                status = TimerStatus.IDLE,
                totalDurationMillis = it.configuredDurationMillis,
                remainingMillis = it.configuredDurationMillis,
                estimatedEndTimeMillis = null
            )
        }
        start()
    }

    fun addOneMinute() {
        val state = _uiState.value
        val extraMillis = 60_000L
        when (state.status) {
            TimerStatus.RUNNING -> {
                endElapsedMillis += extraMillis
                val newRemaining = (endElapsedMillis - elapsedTimeProvider()).coerceAtLeast(0L)
                _uiState.update {
                    it.copy(
                        totalDurationMillis = it.totalDurationMillis + extraMillis,
                        remainingMillis = newRemaining,
                        estimatedEndTimeMillis = wallTimeProvider() + newRemaining
                    )
                }
            }
            TimerStatus.PAUSED -> {
                _uiState.update {
                    it.copy(
                        totalDurationMillis = it.totalDurationMillis + extraMillis,
                        remainingMillis = it.remainingMillis + extraMillis
                    )
                }
            }
            TimerStatus.FINISHED -> {
                alertPlayer.stopAlert()
                val nowElapsed = elapsedTimeProvider()
                endElapsedMillis = nowElapsed + extraMillis
                _uiState.update {
                    it.copy(
                        status = TimerStatus.RUNNING,
                        totalDurationMillis = extraMillis,
                        remainingMillis = extraMillis,
                        estimatedEndTimeMillis = wallTimeProvider() + extraMillis
                    )
                }
                startTicker()
            }
            TimerStatus.IDLE -> adjustMinutes(1)
        }
    }

    fun openKeypad() {
        val state = _uiState.value
        if (state.status != TimerStatus.IDLE) return
        _uiState.update {
            it.copy(
                isKeypadOpen = true,
                keypadDigits = millisToKeypadDigits(it.configuredDurationMillis)
            )
        }
    }

    fun closeKeypad() {
        _uiState.update { it.copy(isKeypadOpen = false) }
    }

    fun appendKeypadDigit(digit: Char) {
        if (!digit.isDigit()) return
        _uiState.update { state ->
            val current = state.keypadDigits
            if (current.isEmpty() && digit == '0') return@update state
            if (current.length >= 6) return@update state
            state.copy(keypadDigits = current + digit)
        }
    }

    fun appendDoubleZero() {
        _uiState.update { state ->
            if (state.keypadDigits.isEmpty()) return@update state
            val available = 6 - state.keypadDigits.length
            if (available <= 0) return@update state
            val toAppend = if (available >= 2) "00" else "0"
            state.copy(keypadDigits = state.keypadDigits + toAppend)
        }
    }

    fun backspaceKeypad() {
        _uiState.update { state ->
            if (state.keypadDigits.isEmpty()) return@update state
            state.copy(keypadDigits = state.keypadDigits.dropLast(1))
        }
    }

    fun clearKeypad() {
        _uiState.update { it.copy(keypadDigits = "") }
    }

    fun confirmKeypad() {
        val digits = _uiState.value.keypadDigits
        val newDuration = keypadDigitsToMillis(digits)
        _uiState.update {
            it.copy(
                isKeypadOpen = false,
                configuredDurationMillis = newDuration,
                totalDurationMillis = newDuration,
                remainingMillis = newDuration
            )
        }
        viewModelScope.launch {
            preferencesStore.setLastDuration(newDuration)
        }
    }

    fun openLabelDialog() {
        _uiState.update { it.copy(isLabelDialogOpen = true) }
    }

    fun closeLabelDialog() {
        _uiState.update { it.copy(isLabelDialogOpen = false) }
    }

    fun updateLabel(label: String) {
        val sanitized = label.trim().take(28)
        _uiState.update {
            it.copy(
                timerLabel = sanitized,
                isLabelDialogOpen = false
            )
        }
        viewModelScope.launch {
            preferencesStore.setLastLabel(sanitized)
        }
    }

    fun toggleSound() {
        val next = !_uiState.value.soundEnabled
        _uiState.update { it.copy(soundEnabled = next) }
        if (!next && !_uiState.value.vibrationEnabled && _uiState.value.status == TimerStatus.FINISHED) {
            alertPlayer.stopAlert()
        }
        viewModelScope.launch {
            preferencesStore.setSoundEnabled(next)
        }
    }

    fun toggleVibration() {
        val next = !_uiState.value.vibrationEnabled
        _uiState.update { it.copy(vibrationEnabled = next) }
        if (!next && !_uiState.value.soundEnabled && _uiState.value.status == TimerStatus.FINISHED) {
            alertPlayer.stopAlert()
        }
        viewModelScope.launch {
            preferencesStore.setVibrationEnabled(next)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val remaining = (endElapsedMillis - elapsedTimeProvider()).coerceAtLeast(0L)
                if (remaining <= 0L) {
                    onTimerFinished()
                    break
                } else {
                    _uiState.update { it.copy(remainingMillis = remaining) }
                    delay(50L)
                }
            }
        }
    }

    private fun onTimerFinished() {
        stopTicker()
        val state = _uiState.value
        _uiState.update {
            it.copy(
                status = TimerStatus.FINISHED,
                remainingMillis = 0L,
                estimatedEndTimeMillis = null
            )
        }
        alertPlayer.startAlert(
            soundEnabled = state.soundEnabled,
            vibrationEnabled = state.vibrationEnabled
        )
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    override fun onCleared() {
        super.onCleared()
        stopTicker()
        alertPlayer.stopAlert()
    }

    companion object {
        fun factory(
            preferencesStore: TimerPreferencesStore,
            alertPlayer: TimerAlertPlayer
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TimerViewModel(
                    preferencesStore = preferencesStore,
                    alertPlayer = alertPlayer
                ) as T
            }
        }
    }
}
