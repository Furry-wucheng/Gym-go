# UI Layer — Agent Guide

Location: `app/src/main/java/com/gymgo/app/ui/`

## File Map

| Subpackage / File | Responsibility |
| --- | --- |
| `navigation/GymGoApp.kt` | Root `Scaffold` with 4-tab `NavigationBar` (`TODAY`, `PLAN`, `STATS`, `SETTINGS`), `ActiveTimerBanner`, `SnackbarHost`, `FLAG_KEEP_SCREEN_ON`, and full-screen `PlanEditorScreen` overlay |
| `today/TodayScreen.kt` | Top bar (week `HorizontalPager`, Leke scan/door shortcuts), reorderable exercise `LazyColumn`, `StrengthExerciseCard`, `CardioExerciseCard`, bottom daily note, `ScanFrameIcon` |
| `today/TodayViewModel.kt` | `TodayUiState` combining date, active cycle, session, settings, reactive `lastSessionSummaries`, and history exercise names |
| `today/TodayDialogs.kt` | `PlanDescDialog`, `AddExerciseDialog`, `EditExerciseDialog`, `SwapAlternativeDialog`, `CardioManualLogDialog` |
| `plan/PlanListScreen.kt` | Plan cycle list, JSON import/export, clone-and-shift, delete |
| `plan/PlanEditorScreen.kt` | Full-screen visual editor for cycle metadata, days, and exercises |
| `plan/PlanViewModel.kt` | Plan list/editor state and mutations |
| `stats/StatsScreen.kt` | Segmented switch between `TrainingStatsTab` and `BodySleepTab` |
| `stats/TrainingStatsTab.kt` | Heatmap card (month/year toggle), exercise progress chart, weekly muscle volume chart |
| `stats/BodySleepTab.kt` | Single-metric quick-log cards, bilateral/condition-isolated trend charts, batch entry |
| `stats/StatsViewModel.kt` | `HeatmapViewMode`, `selectedHeatmapMonth`, heatmap/progress/volume/body-metric flows |
| `settings/SettingsScreen.kt` | Theme, `SetCheckMode`, timer toggles, permissions, Leke shortcut URIs, fitness goal, AI review export, local backup, WebDAV config (with path preview) |
| `settings/SettingsViewModel.kt` | Settings persistence, AI review generation, backup & WebDAV actions |
| `components/StepperDialogs.kt` | Unified `ExerciseWeightRepsSheet` (uniform & per-set weight/reps + embedded `"重量次数 / 组间休息"` tab + check-on-confirm + uncheck/warmup/delete pills), `RestSecondsPickerContent`, `TonalPill` |
| `components/Charts.kt` | `MonthlyWorkoutHeatmap`, `WorkoutHeatmap` (52-week), `DateLineChart`, `MuscleVolumeChart` |
| `components/ModernControls.kt` | `GymGoSegmentedControl`, `GymGoChip`, `GymGoSelectField`, `SearchableOptionSheet` |
| `components/ActiveTimerBanner.kt` | Persistent countdown bar docked above the bottom navigation bar |
| `theme/Color.kt`, `Theme.kt`, `Type.kt` | `GymGoColors` semantic tokens (`GymGoTheme.colors`), dark/light/system mapping |

## Conventions & Gotchas

- **Use `GymGoTheme.colors`** (not raw hex colors or mismatched Material 3 defaults) so dark/light themes stay consistent.
- **IME handling**: `GymGoApp` applies `.padding(bottomPadding).consumeWindowInsets(bottomPadding).imePadding()`. ModalBottomSheets apply `.navigationBarsPadding().imePadding()` and should be vertically scrollable when containing tall content or text inputs.
- **Reorderable list indexing**: In `TodayScreen`, exercise items start at index `0` in `LazyColumn` so `sh.calvin.reorderable` indices map 1:1 to `localOrder`. Do not prepend header items before `itemsIndexed(localOrder)` without adjusting the index offset.
- **Unified set sheet & `SetCheckMode`**:
  - `QUICK_CHECK`: tap toggles completion; long-press opens `ExerciseWeightRepsSheet(..., completeOnConfirm = true)`.
  - `CONFIRM_DIALOG`: tap and long-press both open `ExerciseWeightRepsSheet(..., completeOnConfirm = true)`.
  - Clicking the card's `重量 × 次数` cell passes `initialSelectedSetId = null, completeOnConfirm = false`.
  - When `completeOnConfirm` is true and the active set is uncompleted, always invoke `onApplyPerSet` even if `updates` is empty so the set still completes and triggers the rest timer.
- **3-cell metrics strip**: Keep `height(IntrinsicSize.Min)` on the `Row`, `fillMaxHeight()` on all 3 cells, and explicit `lineHeight` on labels/values so CJK and ASCII (`RIR`) cells stay aligned.
- **Top-bar Leke shortcuts**: Left = Scan (`ScanFrameIcon`, hollow corners + center line), Right = Door (`Icons.Rounded.QrCode2`).
