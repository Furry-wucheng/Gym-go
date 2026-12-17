# GymGo — Agent Guide

Offline-first native Android fitness tracker (Kotlin + Jetpack Compose + Material 3 + Room + DataStore).
Application ID: `dev.wucheng.gymgo` · SDK: `minSdk 26`, `compileSdk/targetSdk 36` · Java/Kotlin target: 17.

## Commands

Run from repository root (`.\gradlew.bat` on Windows PowerShell 5.1; `./gradlew` on Linux/macOS):

- Unit tests: `./gradlew testDebugUnitTest`
- Debug APK: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- Signed Release APK: `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (requires untracked `mykey` + `keystore.properties`)
- Trigger CI release (after bumping `versionCode`/`versionName` in `app/build.gradle.kts` and pushing):
  `gh workflow run release.yml -f create_release=true`

> Note: On Windows PowerShell 5.1, chain commands with `;` (not `&&`). `settings.gradle.kts` automatically skips Aliyun Maven mirrors when `CI=true`.

## Repository Map

| Path | Responsibility | Deeper Guide |
| --- | --- | --- |
| `app/build.gradle.kts` | Dependencies, SDK levels, `versionCode`/`versionName`, Room schema export | — |
| `.github/workflows/release.yml` | Manual signed release build, Gradle caching (`setup-gradle@v4`), GitHub Release | — |
| `app/src/main/java/com/gymgo/app/MainActivity.kt` | Single-activity host, `enableEdgeToEdge()`, notification permission prompt | — |
| `app/src/main/java/com/gymgo/app/GymGoApplication.kt` | Initializes `AppContainer` and optional one-time seed import | — |
| `app/src/main/java/com/gymgo/app/di/AppContainer.kt` | Manual DI graph, `dbEpoch` flow for DB replacement, seed import | — |
| `app/src/main/java/com/gymgo/app/data/` | Room DB/DAOs, DTOs/enums, DataStore prefs, repositories (incl. WebDAV & backup) | [data/AGENTS.md](app/src/main/java/com/gymgo/app/data/AGENTS.md) |
| `app/src/main/java/com/gymgo/app/ui/` | 4-tab Compose UI, ViewModels, dialogs, custom charts, theme | [ui/AGENTS.md](app/src/main/java/com/gymgo/app/ui/AGENTS.md) |
| `app/src/main/java/com/gymgo/app/timer/` | Drift-free foreground timer service, alarms, Live Updates adapter, in-app audio | [timer/AGENTS.md](app/src/main/java/com/gymgo/app/timer/AGENTS.md) |
| `app/src/main/java/com/gymgo/app/domain/` | Pure domain helpers: `DateUtils` (formatting, 1RM, 7-day MA, rest resolution), `ExerciseLibrary` (140+ offline exercises & fuzzy search), `SamplePlanProvider` | — |
| `app/src/main/java/com/gymgo/app/shortcut/` | `LekeShortcutAccessibilityService` & `LekeLauncher` (8s user-armed shortcut for `com.leoao.fitness`) | — |
| `app/src/test/java/com/gymgo/app/DomainLogicTest.kt` | JVM unit tests for domain helpers, serialization, and WebDAV URL resolution | — |
| `doc/app.md` | Original product/architecture specification | — |

## Global Invariants

1. **Plan vs. session decoupling**: `plan_*` tables are templates. Starting a day copies exercises/sets into `workout_sessions` / `logged_exercises` / `logged_sets`. In-workout edits MUST only mutate session tables, never plan templates.
2. **Date-driven plan status**: `UPCOMING` / `ACTIVE` / `ENDED` are derived purely from `startDate`, `endDate`, and `today` via `DateUtils.computePlanStatus` — never persisted.
3. **3-tier rest duration priority**: Always resolve via `DateUtils.resolveRestSeconds(setRest, exerciseRest, defaultRest)`.
4. **Database replacement safety**: Repositories take `dbProvider: () -> GymGoDatabase` (never cache a stale `GymGoDatabase` or `Dao` instance across imports). Any full `.db` replace must call `GymGoDatabase.closeAndReset()` and increment `AppContainer.dbEpoch`.
5. **Edge-to-edge & IME**: `MainActivity` enables edge-to-edge and `GymGoApp` sets `contentWindowInsets = WindowInsets(0)`. Keep `consumeWindowInsets(bottomPadding).imePadding()` on the content container so keyboards never cover bottom inputs.
6. **No secrets in Git**: Never commit `mykey`, `keystore.properties`, `local.properties`, or personal WebDAV credentials.

## Conventions

- Keep code-level explanations as concise inline comments near the implementation, not copied into `AGENTS.md`.
- User-facing copy is Simplified Chinese; code identifiers and commit messages follow existing repo conventions (English identifiers, conventional commits).
- Add unit tests in `DomainLogicTest.kt` when changing pure domain logic (`DateUtils`, `ExerciseLibrary`, `WebDavRepository.resolveDirUrl`, etc.).
