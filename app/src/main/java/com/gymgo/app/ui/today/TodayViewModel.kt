package com.gymgo.app.ui.today

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gymgo.app.data.db.LoggedExerciseEntity
import com.gymgo.app.data.db.LoggedExerciseWithSets
import com.gymgo.app.data.db.LoggedSetEntity
import com.gymgo.app.data.db.PlanCycleWithDays
import com.gymgo.app.data.db.PlanDayWithExercises
import com.gymgo.app.data.db.WorkoutSessionWithDetails
import com.gymgo.app.data.model.AlternativeExercise
import com.gymgo.app.data.prefs.SettingsDataStore
import com.gymgo.app.data.prefs.UserSettings
import com.gymgo.app.data.repo.NewExerciseInput
import com.gymgo.app.data.repo.PlanRepository
import com.gymgo.app.data.repo.SetDraftUpdate
import com.gymgo.app.data.repo.WorkoutRepository
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.timer.WorkoutTimerService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TodayUiState(
    val selectedDate: LocalDate = DateUtils.today(),
    val activeCycle: PlanCycleWithDays? = null,
    val matchedPlanDay: PlanDayWithExercises? = null,
    val session: WorkoutSessionWithDetails? = null,
    val settings: UserSettings = UserSettings(),
    val lastSessionSummaries: Map<String, String> = emptyMap(),
    val historyExerciseNames: List<String> = emptyList()
) {
    val exercises: List<LoggedExerciseWithSets>
        get() = session?.sortedExercises ?: emptyList()

    val isRestDayWithoutSession: Boolean
        get() = session == null && matchedPlanDay?.day?.isRestDay == true

    val completedWorkingSets: Int
        get() = exercises.sumOf { ex -> ex.sets.count { it.completed && !it.isWarmup } }

    val totalWorkingSets: Int
        get() = exercises.sumOf { ex -> ex.sets.count { !it.isWarmup } }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val appContext: Context,
    private val workoutRepository: WorkoutRepository,
    private val planRepository: PlanRepository,
    private val settingsDataStore: SettingsDataStore,
    private val dbEpoch: StateFlow<Int>
) : ViewModel() {

    private val _selectedDate = MutableStateFlow(DateUtils.today())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val dateAndEpoch = combine(_selectedDate, dbEpoch) { d, e -> d to e }

    private val sessionFlow = dateAndEpoch.flatMapLatest { (date, _) ->
        workoutRepository.observeSessionByDate(date)
    }

    private val activeCycleFlow = dateAndEpoch.flatMapLatest { (date, _) ->
        planRepository.observeActiveCycleForDate(DateUtils.formatIso(date))
    }

    private val lastSummariesFlow = combine(dateAndEpoch, sessionFlow) { (date, _), session ->
        date to (session?.exercises?.map { it.exercise.name }?.distinct() ?: emptyList())
    }.flatMapLatest { (date, names) ->
        workoutRepository.observeLastSessionSummaries(names, date)
    }

    private val historyNamesFlow = dbEpoch.flatMapLatest {
        workoutRepository.observeDistinctAllExerciseNames()
    }

    val uiState: StateFlow<TodayUiState> = combine(
        _selectedDate,
        activeCycleFlow,
        sessionFlow,
        settingsDataStore.settingsFlow,
        combine(lastSummariesFlow, historyNamesFlow) { s, h -> s to h }
    ) { date, cycle, session, settings, (summaries, history) ->
        val planDay = cycle?.days?.firstOrNull { it.day.dayOfWeek == date.dayOfWeek.value }
        TodayUiState(
            selectedDate = date,
            activeCycle = cycle,
            matchedPlanDay = planDay,
            session = session,
            settings = settings,
            lastSessionSummaries = summaries,
            historyExerciseNames = history
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState())

    private var lastDeletedSnapshot: LoggedExerciseWithSets? = null

    init {
        viewModelScope.launch {
            dateAndEpoch.collect { (date, _) ->
                if (!date.isAfter(DateUtils.today())) {
                    workoutRepository.ensureSessionForTrainingDay(date)
                }
            }
        }
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun shiftWeek(weeks: Long) {
        _selectedDate.value = _selectedDate.value.plusWeeks(weeks)
    }

    fun jumpToToday() {
        _selectedDate.value = DateUtils.today()
    }

    fun startPlannedDayNow() {
        viewModelScope.launch {
            workoutRepository.ensureSessionForTrainingDay(_selectedDate.value)
        }
    }

    fun toggleSet(exercise: LoggedExerciseEntity, set: LoggedSetEntity) {
        viewModelScope.launch {
            val nowCompleted = workoutRepository.toggleSetCompleted(set)
            val settings = uiState.value.settings
            if (nowCompleted && !set.isWarmup && settings.autoStartRestTimer) {
                val rest = DateUtils.resolveRestSeconds(set.restSeconds, exercise.restSeconds, settings.defaultRestSeconds)
                WorkoutTimerService.startRestTimer(appContext, rest, exercise.name)
            }
        }
    }

    fun updateSetWeight(set: LoggedSetEntity, weightKg: Double?, applyToFollowing: Boolean = false) {
        viewModelScope.launch {
            workoutRepository.updateSetWeight(set, weightKg, applyToFollowing)
        }
    }

    fun updateExerciseWeightAndReps(
        loggedExerciseId: Long,
        weightKg: Double?,
        reps: Int? = null,
        updateRest: Boolean = false,
        restSeconds: Int? = null,
        includeCompleted: Boolean = false
    ) {
        viewModelScope.launch {
            workoutRepository.updateExerciseWeightAndReps(
                loggedExerciseId = loggedExerciseId,
                weightKg = weightKg,
                reps = reps,
                updateRest = updateRest,
                restSeconds = restSeconds,
                includeCompleted = includeCompleted
            )
        }
    }

    fun updateSetsAndOptionallyComplete(
        exercise: LoggedExerciseEntity,
        updates: List<SetDraftUpdate>,
        completeSetId: Long? = null
    ) {
        viewModelScope.launch {
            val newlyCompleted = workoutRepository.updateSetsAndOptionallyComplete(
                loggedExerciseId = exercise.id,
                updates = updates,
                completeSetId = completeSetId
            )
            val settings = uiState.value.settings
            if (newlyCompleted != null && !newlyCompleted.isWarmup && settings.autoStartRestTimer) {
                val rest = DateUtils.resolveRestSeconds(newlyCompleted.restSeconds, exercise.restSeconds, settings.defaultRestSeconds)
                WorkoutTimerService.startRestTimer(appContext, rest, exercise.name)
            }
        }
    }

    fun updateSetReps(set: LoggedSetEntity, reps: Int?) {
        viewModelScope.launch {
            workoutRepository.updateSet(set.copy(reps = reps))
        }
    }

    fun updateSetRir(set: LoggedSetEntity, rir: Double?) {
        viewModelScope.launch {
            workoutRepository.updateSet(set.copy(rir = rir))
        }
    }

    fun toggleSetWarmup(set: LoggedSetEntity) {
        viewModelScope.launch {
            workoutRepository.updateSet(set.copy(isWarmup = !set.isWarmup))
        }
    }

    fun updateSetRestSeconds(set: LoggedSetEntity, restSeconds: Int?) {
        viewModelScope.launch {
            val normalized = restSeconds?.takeIf { it > 0 }?.coerceIn(15, 600)
            workoutRepository.updateSet(set.copy(restSeconds = normalized))
        }
    }

    fun addSet(loggedExerciseId: Long) {
        viewModelScope.launch {
            workoutRepository.addSet(loggedExerciseId)
        }
    }

    fun deleteSet(set: LoggedSetEntity) {
        viewModelScope.launch {
            workoutRepository.deleteSet(set)
        }
    }

    fun startCardioCountdown(exercise: LoggedExerciseEntity, set: LoggedSetEntity, durationSec: Int) {
        WorkoutTimerService.startCardioTimer(appContext, durationSec, exercise.name, set.id)
    }

    fun completeCardioManual(
        setId: Long,
        durationSec: Int,
        inclinePct: Double?,
        speedKmh: Double?,
        avgHr: Int?,
        markCompleted: Boolean = true
    ) {
        viewModelScope.launch {
            workoutRepository.completeCardioSet(setId, durationSec, inclinePct, speedKmh, avgHr, markCompleted)
        }
    }

    fun insertExercise(input: NewExerciseInput, insertAtIndex: Int? = null) {
        viewModelScope.launch {
            workoutRepository.insertExercise(_selectedDate.value, input, insertAtIndex)
        }
    }

    fun updateExercise(
        exercise: LoggedExerciseEntity,
        name: String,
        targetMuscle: String,
        repRange: String,
        targetRir: String,
        restSeconds: Int,
        cue: String
    ) {
        viewModelScope.launch {
            workoutRepository.updateExercise(exercise, name, targetMuscle, repRange, targetRir, restSeconds, cue)
        }
    }

    fun swapExercise(item: LoggedExerciseWithSets, alt: AlternativeExercise) {
        viewModelScope.launch {
            workoutRepository.swapExercise(_selectedDate.value, item, alt)
        }
    }

    fun deleteExercise(item: LoggedExerciseWithSets) {
        lastDeletedSnapshot = item
        viewModelScope.launch {
            workoutRepository.deleteExercise(item)
        }
    }

    fun undoDeleteExercise() {
        val snapshot = lastDeletedSnapshot ?: return
        lastDeletedSnapshot = null
        viewModelScope.launch {
            workoutRepository.restoreExercise(snapshot)
        }
    }

    fun reorderExercises(orderedIds: List<Long>) {
        val sessionId = uiState.value.session?.session?.id ?: return
        viewModelScope.launch {
            workoutRepository.reorderExercises(sessionId, orderedIds)
        }
    }

    fun updateNote(note: String) {
        viewModelScope.launch {
            workoutRepository.updateSessionNote(_selectedDate.value, note)
        }
    }

    fun startManualRestTimer(seconds: Int, label: String) {
        WorkoutTimerService.startRestTimer(appContext, seconds, label)
    }

    companion object {
        fun factory(
            appContext: Context,
            workoutRepository: WorkoutRepository,
            planRepository: PlanRepository,
            settingsDataStore: SettingsDataStore,
            dbEpoch: StateFlow<Int>
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TodayViewModel(appContext, workoutRepository, planRepository, settingsDataStore, dbEpoch) as T
            }
        }
    }
}
