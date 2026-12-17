package com.gymgo.app.di

import android.content.Context
import android.util.Log
import com.gymgo.app.data.db.GymGoDatabase
import com.gymgo.app.data.prefs.SettingsDataStore
import com.gymgo.app.data.repo.BodyMetricRepository
import com.gymgo.app.data.repo.ExportBackupRepository
import com.gymgo.app.data.repo.PlanRepository
import com.gymgo.app.data.repo.WebDavRepository
import com.gymgo.app.data.repo.WorkoutRepository
import com.gymgo.app.timer.DefaultTimerNotificationAdapter
import com.gymgo.app.timer.TimerNotificationAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

class AppContainer(private val appContext: Context) {

    private val _dbEpoch = MutableStateFlow(0)
    val dbEpoch: StateFlow<Int> = _dbEpoch.asStateFlow()

    val database: GymGoDatabase
        get() = GymGoDatabase.getInstance(appContext)

    val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)

    val timerNotificationAdapter: TimerNotificationAdapter =
        DefaultTimerNotificationAdapter(appContext).apply { ensureChannels() }

    val planRepository: PlanRepository = PlanRepository(dbProvider = { database })

    val workoutRepository: WorkoutRepository = WorkoutRepository(
        dbProvider = { database },
        planRepository = planRepository
    )

    val bodyMetricRepository: BodyMetricRepository = BodyMetricRepository(dbProvider = { database })

    val exportBackupRepository: ExportBackupRepository = ExportBackupRepository(
        context = appContext,
        dbProvider = { database },
        settingsDataStore = settingsDataStore,
        onDatabaseReplaced = {
            GymGoDatabase.getInstance(appContext)
            _dbEpoch.value = _dbEpoch.value + 1
        }
    )

    val webDavRepository: WebDavRepository = WebDavRepository(
        exportBackupRepository = exportBackupRepository,
        settingsDataStore = settingsDataStore
    )

    /**
     * One-time seed import from app-private external files dir (`auto_import_once.json`).
     * Only executes when the database is completely empty, then immediately deletes the file.
     */
    suspend fun tryAutoImportSeedIfEmpty() = withContext(Dispatchers.IO) {
        val dir = appContext.getExternalFilesDir(null) ?: return@withContext
        val seedFile = File(dir, "auto_import_once.json")
        if (!seedFile.exists() || !seedFile.isFile) return@withContext
        runCatching {
            val hasPlans = database.planDao().getAllCycles().isNotEmpty()
            val hasSessions = database.workoutDao().getAllSessions().isNotEmpty()
            if (!hasPlans && !hasSessions) {
                val raw = seedFile.readText(Charsets.UTF_8)
                exportBackupRepository.importFullBackupJson(raw).getOrThrow()
                Log.i("GymGoSeed", "Imported auto_import_once.json successfully")
                seedFile.delete()
                _dbEpoch.value = _dbEpoch.value + 1
            }
        }.onFailure { e ->
            Log.e("GymGoSeed", "Failed to import auto_import_once.json", e)
        }
    }
}
