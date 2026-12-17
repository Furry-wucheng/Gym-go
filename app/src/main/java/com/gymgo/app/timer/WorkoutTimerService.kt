package com.gymgo.app.timer

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.gymgo.app.GymGoApplication
import com.gymgo.app.data.prefs.LiveUpdatePillMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Drift-free ForegroundService countdown timer.
 * Uses [SystemClock.elapsedRealtime] as the single source of truth for [endElapsedRealtime],
 * and registers an exact [AlarmManager] wake-up alarm so Doze mode never delays completion alerts.
 */
class WorkoutTimerService : Service() {

    companion object {
        const val ACTION_START = "com.gymgo.app.timer.START"
        const val ACTION_ADJUST = "com.gymgo.app.timer.ADJUST"
        const val ACTION_STOP = "com.gymgo.app.timer.STOP"

        const val EXTRA_DURATION_SEC = "extra_duration_sec"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_LINKED_SET_ID = "extra_linked_set_id"
        const val EXTRA_DELTA_MS = "extra_delta_ms"
        const val EXTRA_TIMER_ID = "extra_timer_id"

        @Volatile
        var isRunning: Boolean = false
            private set

        private const val ALARM_REQUEST_CODE = 2001

        fun startRestTimer(context: Context, durationSec: Int, exerciseName: String) {
            startTimer(
                context = context,
                durationSec = durationSec,
                label = exerciseName,
                mode = TimerMode.REST,
                linkedSetId = null
            )
        }

        fun startCardioTimer(context: Context, durationSec: Int, exerciseName: String, setId: Long) {
            startTimer(
                context = context,
                durationSec = durationSec,
                label = exerciseName,
                mode = TimerMode.CARDIO,
                linkedSetId = setId
            )
        }

        private fun startTimer(
            context: Context,
            durationSec: Int,
            label: String,
            mode: TimerMode,
            linkedSetId: Long?
        ) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_SEC, durationSec.coerceAtLeast(1))
                putExtra(EXTRA_LABEL, label)
                putExtra(EXTRA_MODE, mode.name)
                if (linkedSetId != null) putExtra(EXTRA_LINKED_SET_ID, linkedSetId)
            }
            context.startForegroundService(intent)
        }

        fun adjustTimer(context: Context, deltaMs: Long) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_ADJUST
                putExtra(EXTRA_DELTA_MS, deltaMs)
            }
            runCatching { context.startService(intent) }
        }

        fun stopTimer(context: Context) {
            val intent = Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private lateinit var notificationAdapter: TimerNotificationAdapter
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var powerManager: PowerManager
    private lateinit var keyguardManager: KeyguardManager
    private var screenReceiverRegistered: Boolean = false
    @Volatile
    private var pillMode: LiveUpdatePillMode = LiveUpdatePillMode.UNLOCKED_ONLY

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val active = TimerStateHolder.activeTimer.value ?: return
            if (active.remainingMs() <= 0L) return
            if (pillMode != LiveUpdatePillMode.UNLOCKED_ONLY) return
            // On ACTION_SCREEN_OFF, isInteractive may still read true for a brief moment.
            val forceScreenOff = intent?.action == Intent.ACTION_SCREEN_OFF
            val includeShort = shouldIncludeShortCriticalText(forceScreenOff = forceScreenOff)
            notificationManager.notify(
                DefaultTimerNotificationAdapter.ONGOING_NOTIFICATION_ID,
                notificationAdapter.buildOngoingNotification(active, includeShortCriticalText = includeShort)
            )
            startMonitorLoop(active, initialIncludeShort = includeShort)
        }
    }

    override fun onCreate() {
        super.onCreate()
        notificationAdapter = DefaultTimerNotificationAdapter(this).apply { ensureChannels() }
        alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

        // Observe setting changes live so toggling pill mode takes effect immediately on an active timer.
        val settingsDataStore = (application as GymGoApplication).container.settingsDataStore
        serviceScope.launch {
            settingsDataStore.settingsFlow
                .map { it.liveUpdatePillMode }
                .distinctUntilChanged()
                .collect { mode ->
                    pillMode = mode
                    val active = TimerStateHolder.activeTimer.value
                    if (isRunning && active != null && active.remainingMs() > 0L) {
                        val includeShort = shouldIncludeShortCriticalText()
                        notificationManager.notify(
                            DefaultTimerNotificationAdapter.ONGOING_NOTIFICATION_ID,
                            notificationAdapter.buildOngoingNotification(active, includeShortCriticalText = includeShort)
                        )
                        startMonitorLoop(active, initialIncludeShort = includeShort)
                    }
                }
        }

        if (Build.VERSION.SDK_INT >= 36) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(this, screenStateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            screenReceiverRegistered = true
        }
    }

    private fun shouldIncludeShortCriticalText(forceScreenOff: Boolean = false): Boolean {
        if (Build.VERSION.SDK_INT < 36 || !notificationAdapter.canPostPromoted()) return false
        return when (pillMode) {
            LiveUpdatePillMode.NATIVE_AOSP -> false
            LiveUpdatePillMode.ALWAYS_TICK -> true
            LiveUpdatePillMode.UNLOCKED_ONLY -> !forceScreenOff && powerManager.isInteractive && !keyguardManager.isKeyguardLocked
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val durationSec = intent.getIntExtra(EXTRA_DURATION_SEC, 90).coerceAtLeast(1)
                val label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "训练" }
                val modeName = intent.getStringExtra(EXTRA_MODE) ?: TimerMode.REST.name
                val mode = runCatching { TimerMode.valueOf(modeName) }.getOrDefault(TimerMode.REST)
                val linkedSetId = intent.getLongExtra(EXTRA_LINKED_SET_ID, -1L).takeIf { it > 0L }
                beginTimer(durationSec, label, mode, linkedSetId)
            }

            ACTION_ADJUST -> {
                val deltaMs = intent.getLongExtra(EXTRA_DELTA_MS, 0L)
                adjustCurrentTimer(deltaMs)
            }

            ACTION_STOP -> {
                cancelAndStop()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginTimer(durationSec: Int, label: String, mode: TimerMode, linkedSetId: Long?) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val durationMs = durationSec * 1000L
        val snapshot = ActiveTimerSnapshot(
            timerId = TimerStateHolder.allocateId(),
            mode = mode,
            label = label,
            totalDurationMs = durationMs,
            endElapsedRealtime = nowElapsed + durationMs,
            endWallClockMillis = nowWall + durationMs,
            linkedSetId = linkedSetId,
            linkedExerciseName = label
        )
        notificationManager.cancel(DefaultTimerNotificationAdapter.FINISHED_NOTIFICATION_ID)
        TimerStateHolder.update(snapshot)
        scheduleExactAlarm(snapshot)

        isRunning = true
        val includeShort = shouldIncludeShortCriticalText()
        val notification = notificationAdapter.buildOngoingNotification(snapshot, includeShortCriticalText = includeShort)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                DefaultTimerNotificationAdapter.ONGOING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(DefaultTimerNotificationAdapter.ONGOING_NOTIFICATION_ID, notification)
        }
        startMonitorLoop(snapshot, initialIncludeShort = includeShort)
    }

    private fun adjustCurrentTimer(deltaMs: Long) {
        val current = TimerStateHolder.activeTimer.value ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val newRemaining = (current.remainingMs(nowElapsed) + deltaMs).coerceAtLeast(1000L)
        val newTotal = (current.totalDurationMs + deltaMs).coerceAtLeast(newRemaining)
        val updated = current.copy(
            totalDurationMs = newTotal,
            endElapsedRealtime = nowElapsed + newRemaining,
            endWallClockMillis = nowWall + newRemaining
        )
        TimerStateHolder.update(updated)
        scheduleExactAlarm(updated)
        val includeShort = shouldIncludeShortCriticalText()
        notificationManager.notify(
            DefaultTimerNotificationAdapter.ONGOING_NOTIFICATION_ID,
            notificationAdapter.buildOngoingNotification(updated, includeShortCriticalText = includeShort)
        )
        startMonitorLoop(updated, initialIncludeShort = includeShort)
    }

    private fun startMonitorLoop(
        snapshot: ActiveTimerSnapshot,
        initialIncludeShort: Boolean = shouldIncludeShortCriticalText()
    ) {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            var lastNotifiedSec = ((snapshot.remainingMs() + 999L) / 1000L).toInt()
            var lastIncludedShort = initialIncludeShort
            while (true) {
                val active = TimerStateHolder.activeTimer.value ?: break
                if (active.timerId != snapshot.timerId) break
                val remaining = active.remainingMs()
                if (remaining <= 0L) {
                    TimerCompletionHandler.handleCompletion(
                        context = applicationContext,
                        timerId = active.timerId,
                        label = active.label,
                        mode = active.mode,
                        linkedSetId = active.linkedSetId,
                        plannedDurationSec = (active.totalDurationMs / 1000L).toInt()
                    )
                    break
                }
                val currentSec = ((remaining + 999L) / 1000L).toInt()
                val includeShort = shouldIncludeShortCriticalText()
                if (includeShort != lastIncludedShort || (includeShort && currentSec != lastNotifiedSec)) {
                    lastIncludedShort = includeShort
                    lastNotifiedSec = currentSec
                    notificationManager.notify(
                        DefaultTimerNotificationAdapter.ONGOING_NOTIFICATION_ID,
                        notificationAdapter.buildOngoingNotification(active, includeShortCriticalText = includeShort)
                    )
                }
                if (includeShort) {
                    val msToNextBoundary = ((remaining - 1L) % 1000L) + 15L
                    delay(msToNextBoundary.coerceIn(100L, 1000L))
                } else {
                    // SystemUI ticks the native chronometer; AlarmManager handles Doze wake-up.
                    delay(remaining.coerceAtMost(10_000L))
                }
            }
        }
    }

    private fun scheduleExactAlarm(snapshot: ActiveTimerSnapshot) {
        val pendingIntent = buildAlarmPendingIntent(snapshot)
        alarmManager.cancel(pendingIntent)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                snapshot.endElapsedRealtime,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                snapshot.endElapsedRealtime,
                pendingIntent
            )
        }
    }

    private fun cancelAlarm() {
        val intent = Intent(this, TimerAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            this,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildAlarmPendingIntent(snapshot: ActiveTimerSnapshot): PendingIntent {
        val intent = Intent(this, TimerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_TIMER_ID, snapshot.timerId)
            putExtra(EXTRA_LABEL, snapshot.label)
            putExtra(EXTRA_MODE, snapshot.mode.name)
            putExtra(EXTRA_DURATION_SEC, (snapshot.totalDurationMs / 1000L).toInt())
            snapshot.linkedSetId?.let { putExtra(EXTRA_LINKED_SET_ID, it) }
        }
        return PendingIntent.getBroadcast(
            this,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelAndStop() {
        monitorJob?.cancel()
        cancelAlarm()
        TimerStateHolder.update(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            screenReceiverRegistered = false
        }
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
