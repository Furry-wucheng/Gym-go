# Timer & Alert Layer — Agent Guide

Location: `app/src/main/java/com/gymgo/app/timer/`

## File Map

| File | Responsibility |
| --- | --- |
| `TimerState.kt` | `TimerMode` (`REST` / `CARDIO`), `ActiveTimerSnapshot` (elapsed-realtime deadline), `TimerStateHolder` singleton flow & ID-based completion deduplication |
| `WorkoutTimerService.kt` | `ForegroundService` (`specialUse`) owning timer lifecycle, `startRestTimer` / `startCardioTimer` / `adjustTimer` / `stopTimer` |
| `TimerAlarmReceiver.kt` | `BroadcastReceiver` for `AlarmManager` fallback wakeups during Doze |
| `TimerNotificationAdapter.kt` | Notification builder abstracting Android 16+ Live Updates (`setRequestPromotedOngoing`) with graceful fallback to standard ongoing chronometer notification |
| `InAppTimerAudio.kt` | `TimerCompletionHandler` + synthesized `AudioTrack` chime on `USAGE_ALARM` (with brief audio focus ducking) and `VibrationAttributes.USAGE_ALARM` |

## Key Invariants

- **Never count down with `delay(1000)`**: Always compute remaining time from `SystemClock.elapsedRealtime()` against `endElapsedRealtime` so timers never drift across backgrounding or Doze.
- **No custom `RemoteViews`**: Live Updates (API 36+) strictly require standard notifications (`setOngoing(true)`, `setUsesChronometer(true)`, `setChronometerCountDown(true)`, `setRequestPromotedOngoing(true)`). Custom `RemoteViews` cause the OS to downgrade/reject the capsule.
- **Configurable Live Updates pill mode (`LiveUpdatePillMode`)**: Controlled from Settings (observed live in `WorkoutTimerService`):
  - `UNLOCKED_ONLY` (default, HyperOS-friendly): ticks `shortCriticalText` every second when awake & unlocked; on `ACTION_SCREEN_OFF` / lock sends one update **without** `shortCriticalText` (so the pill shows the title instead of freezing on a stale second) and stops ticking.
  - `ALWAYS_TICK`: ticks `shortCriticalText` every second even while locked/AOD (on the silent `IMPORTANCE_DEFAULT` channel `gymgo_timer_ongoing_v2`).
  - `NATIVE_AOSP`: omits `shortCriticalText` and never calls per-second `notify()`; relies purely on `setUsesChronometer(true)` + `endWallClockMillis`.
  - Always call `ensureChannels()` only once in `onCreate()`, never inside `buildOngoingNotification()`.
- **Deduplicate completion**: Both the foreground service and `TimerAlarmReceiver` can fire near expiration; guard completion sound/vibration/cardio auto-complete using `TimerStateHolder` timer ID checks.
- **Audio stream**: Completion chimes route through `USAGE_ALARM` (not notification channel sound) so they stay reliable across OEM ROMs and briefly duck background music instead of killing it.
