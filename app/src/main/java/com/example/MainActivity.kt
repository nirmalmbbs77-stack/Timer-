package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.TimerAlertController
import com.example.data.TimerPreferencesRepository
import com.example.ui.theme.TempoTheme
import com.example.ui.timer.TimerScreen
import com.example.ui.timer.TimerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val preferencesRepository = TimerPreferencesRepository(applicationContext)
        val alertController = TimerAlertController(applicationContext)

        setContent {
            TempoTheme {
                val timerViewModel: TimerViewModel = viewModel(
                    factory = TimerViewModel.factory(
                        preferencesStore = preferencesRepository,
                        alertPlayer = alertController
                    )
                )
                TimerScreen(viewModel = timerViewModel)
            }
        }
    }
}
