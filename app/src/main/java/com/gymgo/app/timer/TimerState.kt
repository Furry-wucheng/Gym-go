package com.gymgo.app.timer

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

enum class TimerMode(val label: String) {
    REST("组间休息"),
    CARDIO("有氧倒计时")
}

data class ActiveTimerSnapshot(
    val timerId: Long,
    val mode: TimerMode,
    val label: String,
    val totalDurationMs: Long,
    val endElapsedRealtime: Long,
    val endWallClockMillis: Long,
    val linkedSetId: Long? = null,
    val linkedExerciseName: String? = null
) {
    fun remainingMs(nowElapsed: Long = SystemClock.elapsedRealtime()): Long =
        (endElapsedRealtime - nowElapsed).coerceAtLeast(0L)

    fun elapsedMs(nowElapsed: Long = SystemClock.elapsedRealtime()): Long =
        (totalDurationMs - remainingMs(nowElapsed)).coerceAtLeast(0L)

    val isExpired: Boolean
        get() = remainingMs() <= 0L
}

object TimerStateHolder {
    private val nextId = AtomicLong(1L)
    private val lastCompletedTimerId = AtomicLong(-1L)

    private val _activeTimer = MutableStateFlow<ActiveTimerSnapshot?>(null)
    val activeTimer: StateFlow<ActiveTimerSnapshot?> = _activeTimer.asStateFlow()

    fun allocateId(): Long = nextId.getAndIncrement()

    fun update(snapshot: ActiveTimerSnapshot?) {
        _activeTimer.value = snapshot
    }

    /**
     * Atomically marks [timerId] as finished so both the service tick loop
     * and the exact AlarmManager broadcast do not fire duplicate alerts.
     */
    fun markCompletedOnce(timerId: Long): Boolean {
        val prev = lastCompletedTimerId.get()
        if (prev == timerId) return false
        return lastCompletedTimerId.compareAndSet(prev, timerId)
    }
}
