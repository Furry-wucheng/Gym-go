package com.gymgo.app.timer

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.gymgo.app.GymGoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timerId = intent.getLongExtra(WorkoutTimerService.EXTRA_TIMER_ID, -1L)
        if (timerId <= 0L) return
        val label = intent.getStringExtra(WorkoutTimerService.EXTRA_LABEL).orEmpty()
        val modeName = intent.getStringExtra(WorkoutTimerService.EXTRA_MODE) ?: TimerMode.REST.name
        val mode = runCatching { TimerMode.valueOf(modeName) }.getOrDefault(TimerMode.REST)
        val linkedSetId = intent.getLongExtra(WorkoutTimerService.EXTRA_LINKED_SET_ID, -1L).takeIf { it > 0L }
        val durationSec = intent.getIntExtra(WorkoutTimerService.EXTRA_DURATION_SEC, 0)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TimerCompletionHandler.handleCompletion(
                    context = context.applicationContext,
                    timerId = timerId,
                    label = label,
                    mode = mode,
                    linkedSetId = linkedSetId,
                    plannedDurationSec = durationSec
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

object TimerCompletionHandler {
    // Keep the foreground service alive briefly so the ~1.05s in-app chime and ~1.4s vibration
    // finish cleanly under IMPORTANCE_FOREGROUND_SERVICE before HyperOS demotes the process.
    private const val SERVICE_STOP_DELAY_MS = 1_800L

    suspend fun handleCompletion(
        context: Context,
        timerId: Long,
        label: String,
        mode: TimerMode,
        linkedSetId: Long?,
        plannedDurationSec: Int
    ) {
        if (!TimerStateHolder.markCompletedOnce(timerId)) return

        TimerStateHolder.update(null)

        val app = context.applicationContext as? GymGoApplication
        val settings = app?.container?.settingsDataStore?.getSettings()

        if (mode == TimerMode.CARDIO && linkedSetId != null && plannedDurationSec > 0) {
            runCatching {
                app?.container?.workoutRepository?.autoCompleteCardioTimer(linkedSetId, plannedDurationSec)
            }
        }

        val soundOn = settings?.soundOnTimerFinish != false
        val vibrateOn = settings?.vibrateOnTimerFinish != false

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(DefaultTimerNotificationAdapter.ONGOING_NOTIFICATION_ID)
        dispatchFinishedAlert(
            context = context,
            label = label,
            mode = mode,
            soundOn = soundOn,
            vibrateOn = vibrateOn
        )

        if (soundOn || vibrateOn) {
            delay(SERVICE_STOP_DELAY_MS)
        }

        // Stop foreground service only if the user hasn't started a new timer during the grace window
        if (TimerStateHolder.activeTimer.value == null) {
            runCatching {
                context.stopService(Intent(context, WorkoutTimerService::class.java))
            }
        }
    }

    fun sendTestAlert(context: Context, soundOn: Boolean, vibrateOn: Boolean): Boolean {
        return dispatchFinishedAlert(
            context = context.applicationContext,
            label = "测试提醒（应用内置提示音，闹钟音量）",
            mode = TimerMode.REST,
            soundOn = soundOn,
            vibrateOn = vibrateOn
        )
    }

    private fun dispatchFinishedAlert(
        context: Context,
        label: String,
        mode: TimerMode,
        soundOn: Boolean,
        vibrateOn: Boolean
    ): Boolean {
        // Always attempt in-app AudioTrack chime + direct VibrationAttributes.USAGE_ALARM directly
        // so HyperOS 4's per-app notification suppression and RingtoneManager IPC cannot silence it.
        // Only suppress the notification channel's own alert when direct playback succeeded in an
        // active foreground/FGS context; otherwise keep the USAGE_ALARM channel as a fallback.
        val directVibrated = vibrateOn && triggerVibration(context)
        val directSounded = soundOn && InAppTimerAudio.playChime(context)
        val canTrustDirectPlayback = WorkoutTimerService.isRunning || isProcessInForeground()
        val suppressChannelAlert = canTrustDirectPlayback &&
            (!vibrateOn || directVibrated) &&
            (!soundOn || directSounded)

        val adapter = DefaultTimerNotificationAdapter(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(DefaultTimerNotificationAdapter.FINISHED_NOTIFICATION_ID)
        return runCatching {
            nm.notify(
                DefaultTimerNotificationAdapter.FINISHED_NOTIFICATION_ID,
                adapter.buildFinishedNotification(
                    label = label,
                    mode = mode,
                    soundEnabled = soundOn,
                    vibrateEnabled = vibrateOn,
                    suppressChannelAlert = suppressChannelAlert
                )
            )
        }.isSuccess
    }

    private fun isProcessInForeground(): Boolean {
        return runCatching {
            val info = ActivityManager.RunningAppProcessInfo()
            ActivityManager.getMyMemoryState(info)
            info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND ||
                info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
        }.getOrDefault(false)
    }

    private fun triggerVibration(context: Context): Boolean {
        return runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (!vibrator.hasVibrator()) return false
            val effect = VibrationEffect.createWaveform(DefaultTimerNotificationAdapter.VIBRATION_PATTERN, -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, attrs)
            }
            true
        }.getOrDefault(false)
    }
}
