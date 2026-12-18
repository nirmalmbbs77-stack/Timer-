package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

interface TimerAlertPlayer {
    fun startAlert(soundEnabled: Boolean, vibrationEnabled: Boolean)
    fun stopAlert()
}

class TimerAlertController(private val context: Context) : TimerAlertPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ringtone: Ringtone? = null
    private var beepJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    private fun getVibrator(): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun startAlert(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        stopAlert()

        if (soundEnabled) {
            startSound()
        }

        if (vibrationEnabled) {
            startVibration()
        }
    }

    private fun startSound() {
        var ringtoneStarted = false
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

            if (uri != null) {
                val r = RingtoneManager.getRingtone(context, uri)
                if (r != null) {
                    r.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        r.isLooping = true
                    }
                    r.play()
                    ringtone = r
                    ringtoneStarted = true
                }
            }
        } catch (_: Exception) {
            ringtoneStarted = false
        }

        if (!ringtoneStarted) {
            beepJob = scope.launch {
                try {
                    val tg = ToneGenerator(AudioManager.STREAM_ALARM, 85)
                    toneGenerator = tg
                    while (isActive) {
                        tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
                        delay(800L)
                    }
                } catch (_: Exception) {
                    // Ignore when audio hardware is unavailable
                }
            }
        }
    }

    private fun startVibration() {
        try {
            val vibrator = getVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val pattern = longArrayOf(0L, 450L, 350L, 450L, 650L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
            // Ignore when vibrator is unavailable
        }
    }

    override fun stopAlert() {
        beepJob?.cancel()
        beepJob = null

        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null

        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null

        try {
            getVibrator()?.cancel()
        } catch (_: Exception) {
        }
    }
}
