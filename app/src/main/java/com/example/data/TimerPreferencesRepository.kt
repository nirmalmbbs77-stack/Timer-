package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.timerDataStore: DataStore<Preferences> by preferencesDataStore(name = "tempo_timer_prefs")

data class TimerPreferences(
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val lastDurationMillis: Long = 5 * 60 * 1000L,
    val lastLabel: String = ""
)

interface TimerPreferencesStore {
    val preferences: Flow<TimerPreferences>
    suspend fun setSoundEnabled(enabled: Boolean)
    suspend fun setVibrationEnabled(enabled: Boolean)
    suspend fun setLastDuration(durationMillis: Long)
    suspend fun setLastLabel(label: String)
}

class TimerPreferencesRepository(private val context: Context) : TimerPreferencesStore {
    private object Keys {
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val LAST_DURATION_MILLIS = longPreferencesKey("last_duration_millis")
        val LAST_LABEL = stringPreferencesKey("last_label")
    }

    override val preferences: Flow<TimerPreferences> = context.timerDataStore.data.map { prefs ->
        TimerPreferences(
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            lastDurationMillis = prefs[Keys.LAST_DURATION_MILLIS] ?: (5 * 60 * 1000L),
            lastLabel = prefs[Keys.LAST_LABEL] ?: ""
        )
    }

    override suspend fun setSoundEnabled(enabled: Boolean) {
        context.timerDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    override suspend fun setVibrationEnabled(enabled: Boolean) {
        context.timerDataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }
    }

    override suspend fun setLastDuration(durationMillis: Long) {
        context.timerDataStore.edit { it[Keys.LAST_DURATION_MILLIS] = durationMillis }
    }

    override suspend fun setLastLabel(label: String) {
        context.timerDataStore.edit { it[Keys.LAST_LABEL] = label }
    }
}
