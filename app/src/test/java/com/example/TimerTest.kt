package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.audio.TimerAlertPlayer
import com.example.data.TimerPreferences
import com.example.data.TimerPreferencesStore
import com.example.ui.theme.TempoTheme
import com.example.ui.timer.TimerScreen
import com.example.ui.timer.TimerStatus
import com.example.ui.timer.TimerViewModel
import com.example.ui.timer.formatDurationDisplay
import com.example.ui.timer.formatExactDuration
import com.example.ui.timer.keypadDigitsToMillis
import com.example.ui.timer.millisToKeypadDigits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakePreferencesStore(
    initial: TimerPreferences = TimerPreferences()
) : TimerPreferencesStore {
    private val flow = MutableStateFlow(initial)
    override val preferences: Flow<TimerPreferences> = flow

    override suspend fun setSoundEnabled(enabled: Boolean) {
        flow.value = flow.value.copy(soundEnabled = enabled)
    }

    override suspend fun setVibrationEnabled(enabled: Boolean) {
        flow.value = flow.value.copy(vibrationEnabled = enabled)
    }

    override suspend fun setLastDuration(durationMillis: Long) {
        flow.value = flow.value.copy(lastDurationMillis = durationMillis)
    }

    override suspend fun setLastLabel(label: String) {
        flow.value = flow.value.copy(lastLabel = label)
    }
}

private class FakeAlertPlayer : TimerAlertPlayer {
    var alertStartedCount = 0
    var alertStoppedCount = 0
    var isAlertPlaying = false

    override fun startAlert(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        alertStartedCount++
        isAlertPlaying = true
    }

    override fun stopAlert() {
        alertStoppedCount++
        isAlertPlaying = false
    }
}

class TimerModelsUnitTest {
    @Test
    fun `formatDurationDisplay formats minutes and hours cleanly`() {
        assertEquals("00:00", formatDurationDisplay(0L))
        assertEquals("00:01", formatDurationDisplay(500L))
        assertEquals("05:00", formatDurationDisplay(5 * 60_000L))
        assertEquals("1:05:30", formatDurationDisplay((3600 + 5 * 60 + 30) * 1000L))
    }

    @Test
    fun `formatExactDuration formats exact seconds without rounding up`() {
        assertEquals("00:00", formatExactDuration(0L))
        assertEquals("00:00", formatExactDuration(500L))
        assertEquals("01:30", formatExactDuration(90_000L))
    }

    @Test
    fun `keypad digits convert accurately to millis and back`() {
        assertEquals(0L, keypadDigitsToMillis(""))
        assertEquals(30_000L, keypadDigitsToMillis("30"))
        assertEquals((5 * 60 + 30) * 1000L, keypadDigitsToMillis("530"))
        assertEquals((1 * 3600 + 25 * 60) * 1000L, keypadDigitsToMillis("12500"))
        assertEquals("530", millisToKeypadDigits((5 * 60 + 30) * 1000L))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TimerViewModelUnitTest {
    @Test
    fun `countdown transitions through start pause resume finish and dismiss`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            var fakeElapsed = 1_000L
            val prefs = FakePreferencesStore(TimerPreferences(lastDurationMillis = 2_000L))
            val alert = FakeAlertPlayer()

            val vm = TimerViewModel(
                preferencesStore = prefs,
                alertPlayer = alert,
                elapsedTimeProvider = { fakeElapsed },
                wallTimeProvider = { 10_000L + fakeElapsed }
            )
            runCurrent()

            assertEquals(TimerStatus.IDLE, vm.uiState.value.status)
            assertEquals(2_000L, vm.uiState.value.remainingMillis)

            vm.start()
            assertEquals(TimerStatus.RUNNING, vm.uiState.value.status)

            fakeElapsed += 1_000L
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(1_000L, vm.uiState.value.remainingMillis)

            vm.pause()
            assertEquals(TimerStatus.PAUSED, vm.uiState.value.status)

            fakeElapsed += 5_000L // advancing clock while paused should not reduce remaining
            assertEquals(1_000L, vm.uiState.value.remainingMillis)

            vm.resume()
            assertEquals(TimerStatus.RUNNING, vm.uiState.value.status)

            fakeElapsed += 1_050L
            advanceTimeBy(1_100L)
            runCurrent()

            assertEquals(TimerStatus.FINISHED, vm.uiState.value.status)
            assertEquals(0L, vm.uiState.value.remainingMillis)
            assertTrue(alert.isAlertPlaying)
            assertEquals(1, alert.alertStartedCount)

            vm.dismissAlert()
            assertEquals(TimerStatus.IDLE, vm.uiState.value.status)
            assertEquals(2_000L, vm.uiState.value.remainingMillis)
            assertFalse(alert.isAlertPlaying)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `keypad edits update configured duration`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val vm = TimerViewModel(
                preferencesStore = FakePreferencesStore(),
                alertPlayer = FakeAlertPlayer()
            )
            runCurrent()

            vm.openKeypad()
            vm.clearKeypad()
            vm.appendKeypadDigit('1')
            vm.appendDoubleZero()
            vm.confirmKeypad()

            assertEquals(60_000L, vm.uiState.value.configuredDurationMillis)
            assertEquals(60_000L, vm.uiState.value.remainingMillis)
            assertFalse(vm.uiState.value.isKeypadOpen)
        } finally {
            Dispatchers.resetMain()
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimerScreenRobolectricTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `preset selection and start pause reset flow works in UI`() {
        val viewModel = TimerViewModel(
            preferencesStore = FakePreferencesStore(),
            alertPlayer = FakeAlertPlayer()
        )

        composeTestRule.setContent {
            TempoTheme(dynamicColor = false) {
                TimerScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Default 5m is shown
        composeTestRule.onNodeWithTag("start_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("05:00").assertIsDisplayed()

        // Select 10 min preset
        composeTestRule.onNodeWithTag("preset_chip_10m").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("10:00").assertIsDisplayed()

        // Start timer -> pause and reset buttons appear
        composeTestRule.onNodeWithTag("start_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pause_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reset_button").assertIsDisplayed()

        // Pause -> resume button appears
        composeTestRule.onNodeWithTag("pause_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("resume_button").assertIsDisplayed()

        // Reset -> back to 10:00 idle
        composeTestRule.onNodeWithTag("reset_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("start_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("10:00").assertIsDisplayed()
    }
}
