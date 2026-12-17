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
- **HyperOS Super Island pill & no screen-off spam**: Verified on device that HyperOS ignores `setUsesChronometer(true)` in the collapsed pill and shows `contentTitle` when `setShortCriticalText()` is omitted. Therefore keep `setShortCriticalText(timeChip)`, use `IMPORTANCE_DEFAULT` (silent, no vibration) on `gymgo_timer_ongoing_v2`, call `ensureChannels()` only once in `onCreate()` (never inside the loop), and **only** tick `notify()` every second when `API >= 36 && canPostPromoted() && isInteractive && !isKeyguardLocked` (refreshing immediately on `ACTION_SCREEN_ON` / `ACTION_USER_PRESENT`). On lockscreen/AOD, zero `notify()` calls occur.
- **Deduplicate completion**: Both the foreground service and `TimerAlarmReceiver` can fire near expiration; guard completion sound/vibration/cardio auto-complete using `TimerStateHolder` timer ID checks.
- **Audio stream**: Completion chimes route through `USAGE_ALARM` (not notification channel sound) so they stay reliable across OEM ROMs and briefly duck background music instead of killing it.
