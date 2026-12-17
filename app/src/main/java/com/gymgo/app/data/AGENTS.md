# Data Layer — Agent Guide

Location: `app/src/main/java/com/gymgo/app/data/`

## File Map

| Subpackage / File | Responsibility |
| --- | --- |
| `db/Entities.kt` | 7 Room entities (`plan_cycles`, `plan_days`, `plan_exercises`, `workout_sessions`, `logged_exercises`, `logged_sets`, `body_metrics`) and `@Relation` wrappers |
| `db/GymGoDatabase.kt` | Room DB singleton (`gymgo.db`, `version = 2`, `exportSchema = true`), `MIGRATION_1_2`, `closeAndReset()` |
| `db/PlanDao.kt` | Plan cycle/day/exercise queries and mutations |
| `db/WorkoutDao.kt` | Session/exercise/set queries, heatmap aggregation, exercise history, reactive `observeCompletedSetsBeforeDate`, prefill sync helpers |
| `db/BodyMetricDao.kt` | Narrow-table queries for body measurements & sleep |
| `model/Enums.kt` | `ExerciseType`, `PlanStatus`, `MetricType`, `BodySide`, `MetricCondition`, `SleepQuality` |
| `model/JsonModels.kt` | `AppJson` (pretty, `encodeDefaults = true`), `CompactJson`, plan DTOs, `FullBackupJson`, `AiReviewPackageJson`, JSON encode/decode helpers |
| `prefs/SettingsDataStore.kt` | Preferences DataStore (`gymgo_settings`), `UserSettings`, `AppThemeMode`, `SetCheckMode`, `WebDavConfig` (`DEFAULT_WEBDAV_SUBDIR = "GymGo"`), Leke URI defaults |
| `repo/PlanRepository.kt` | Plan CRUD, active cycle lookup, overlap checks, cycle cloning, JSON import/export |
| `repo/WorkoutRepository.kt` | Lazy session creation from plan (`ensureSessionForTrainingDay`), `SetDraftUpdate`, uniform & atomic per-set updates, `observeLastSessionSummaries`, `syncLaterUnstartedPrefills` |
| `repo/BodyMetricRepository.kt` | Single, bilateral, and batch body metric & sleep logging |
| `repo/ExportBackupRepository.kt` | AI review package builder/formatter (Markdown & JSON), full JSON backup/restore, SQLite `.db` export (with `PRAGMA wal_checkpoint(FULL)`) & import |
| `repo/WebDavRepository.kt` | OkHttp WebDAV client (`PROPFIND` test, recursive `MKCOL`, `PUT`/`GET` `gymgo_backup_latest.json`), `resolveDirUrl` & `previewBackupPath` |

## Key Invariants

- **Never cache DAOs**: Access `dbProvider()` via a getter because `importDatabaseFile` resets the Room singleton and bumps `dbEpoch`.
- **Schema changes**: Increment `GymGoDatabase` version and add an explicit `Migration` (do not rely on destructive drops for user data). Room exports schemas to `app/schemas`.
- **Reactive last-session summary & prefill sync**:
  - `TodayViewModel` observes `WorkoutRepository.observeLastSessionSummaries` (Room `Flow`), so edits to any past date immediately update `"上次 ..."` strings.
  - When modifying completed working-set weights/completion on a past date (`toggleSetCompleted`, `updateExerciseWeightAndReps`, `updateSetsAndOptionallyComplete`), `syncLaterUnstartedPrefills` updates later unstarted sessions **only** when their working sets still match the previous prefill (or `null`) and no newer completed session sits in between.
- **WebDAV directory resolution**: `WebDavRepository.resolveDirUrl(rawUrl, directory)` strips `.`/`..`/slashes and skips appending `directory` if `rawUrl` already ends with `/<directory>/` (case-insensitive). Empty string in DataStore means user intentionally cleared it (only `null` defaults to `DEFAULT_WEBDAV_SUBDIR`).
- **AI review export**: `ExportBackupRepository.formatAiReviewAsMarkdown` and `AiReviewPackageJson.note` must explicitly state that exported plan/logs are the **previous phase's actual plan and execution**, not the next phase's plan.
