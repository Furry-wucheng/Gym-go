package com.gymgo.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gymgo.app.data.db.BodyMetricEntity
import com.gymgo.app.data.db.DailyHeatmapRow
import com.gymgo.app.data.db.WorkoutSessionWithDetails
import com.gymgo.app.data.model.BodySide
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.data.model.MetricCondition
import com.gymgo.app.data.model.MetricType
import com.gymgo.app.data.model.SleepQuality
import com.gymgo.app.data.repo.BodyMetricRepository
import com.gymgo.app.data.repo.PlanRepository
import com.gymgo.app.data.repo.WorkoutRepository
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.domain.ExerciseLibrary
import com.gymgo.app.domain.MuscleGroup
import com.gymgo.app.ui.components.MuscleVolumeItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

enum class HeatmapViewMode(val label: String) {
    MONTH("月视图"),
    YEAR("年视图")
}

enum class ProgressMetricMode(val label: String, val unit: String) {
    MAX_WEIGHT("最高重量", "kg"),
    EST_1RM("估算 1RM", "kg"),
    VOLUME("单次容量", "kg")
}

enum class VolumeCountMode(val label: String) {
    DIRECT("仅直接组"),
    WITH_INDIRECT("含协同 +0.5")
}

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val workoutRepository: WorkoutRepository,
    private val planRepository: PlanRepository,
    private val bodyMetricRepository: BodyMetricRepository,
    private val dbEpoch: StateFlow<Int>
) : ViewModel() {

    private val today: LocalDate get() = DateUtils.today()
    private val heatmapStartIso: String get() = DateUtils.formatIso(today.minusWeeks(53))
    private val todayIso: String get() = DateUtils.formatIso(today)

    private val _heatmapViewMode = MutableStateFlow(HeatmapViewMode.MONTH)
    val heatmapViewMode: StateFlow<HeatmapViewMode> = _heatmapViewMode.asStateFlow()

    private val _selectedHeatmapMonth = MutableStateFlow(YearMonth.from(DateUtils.today()))
    val selectedHeatmapMonth: StateFlow<YearMonth> = _selectedHeatmapMonth.asStateFlow()

    val heatmapRows: StateFlow<List<DailyHeatmapRow>> = dbEpoch.flatMapLatest {
        workoutRepository.observeHeatmapData(heatmapStartIso, todayIso)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val heatmapMonthRows: StateFlow<List<DailyHeatmapRow>> = combine(
        _selectedHeatmapMonth,
        dbEpoch
    ) { m, _ -> m }.flatMapLatest { month ->
        workoutRepository.observeHeatmapData(
            DateUtils.formatIso(month.atDay(1)),
            DateUtils.formatIso(month.atEndOfMonth())
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedHeatmapDate = MutableStateFlow<LocalDate?>(null)
    val selectedHeatmapDate: StateFlow<LocalDate?> = _selectedHeatmapDate.asStateFlow()

    val selectedHeatmapSession: StateFlow<WorkoutSessionWithDetails?> = combine(
        _selectedHeatmapDate,
        dbEpoch
    ) { d, _ -> d }.flatMapLatest { date ->
        if (date == null) flowOf(null) else workoutRepository.observeSessionByDate(date)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val strengthExerciseNames: StateFlow<List<String>> = dbEpoch.flatMapLatest {
        workoutRepository.observeDistinctStrengthExerciseNames()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedExerciseName = MutableStateFlow<String?>(null)
    val selectedExerciseName: StateFlow<String?> = _selectedExerciseName.asStateFlow()

    private val _progressMode = MutableStateFlow(ProgressMetricMode.EST_1RM)
    val progressMode: StateFlow<ProgressMetricMode> = _progressMode.asStateFlow()

    val exerciseProgressPoints: StateFlow<List<Pair<LocalDate, Double>>> = combine(
        _selectedExerciseName,
        strengthExerciseNames,
        _progressMode,
        dbEpoch
    ) { selected, names, mode, _ ->
        val effective = selected?.takeIf { it in names } ?: names.firstOrNull()
        effective to mode
    }.flatMapLatest { (name, mode) ->
        if (name == null) {
            flowOf(emptyList())
        } else {
            workoutRepository.observeExerciseHistory(name).map { rows ->
                rows.groupBy { it.date }
                    .mapNotNull { (iso, dayRows) ->
                        val d = DateUtils.parseIso(iso) ?: return@mapNotNull null
                        val valOpt = when (mode) {
                            ProgressMetricMode.MAX_WEIGHT -> dayRows.mapNotNull { it.weightKg }.maxOrNull()
                            ProgressMetricMode.EST_1RM -> dayRows.mapNotNull { r ->
                                val w = r.weightKg ?: return@mapNotNull null
                                val reps = r.reps ?: return@mapNotNull null
                                DateUtils.estimateEpley1Rm(w, reps)
                            }.maxOrNull()
                            ProgressMetricMode.VOLUME -> dayRows.sumOf { r ->
                                (r.weightKg ?: 0.0) * (r.reps ?: 0)
                            }.takeIf { it > 0.0 }
                        }
                        valOpt?.let { d to it }
                    }
                    .sortedBy { it.first }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _volumeCountMode = MutableStateFlow(VolumeCountMode.DIRECT)
    val volumeCountMode: StateFlow<VolumeCountMode> = _volumeCountMode.asStateFlow()

    val weeklyMuscleVolume: StateFlow<List<MuscleVolumeItem>> = combine(dbEpoch, _volumeCountMode) { e, m -> e to m }
        .flatMapLatest { (_, mode) ->
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val sunday = monday.plusDays(6)
            val weekDates = (0L..6L).map { monday.plusDays(it) }
            val includeIndirect = mode == VolumeCountMode.WITH_INDIRECT

            combine(
                workoutRepository.observeSessionsInRange(DateUtils.formatIso(monday), DateUtils.formatIso(sunday)),
                planRepository.observeAllCyclesWithDays()
            ) { sessions, allCycles ->
                val actualMap = mutableMapOf<MuscleGroup, Double>()
                sessions.forEach { s ->
                    s.exercises.forEach { ex ->
                        if (ex.exercise.type == ExerciseType.STRENGTH.name) {
                            val done = ex.sets.count { it.completed && !it.isWarmup }.toDouble()
                            if (done > 0.0) {
                                val (primary, secondary) = ExerciseLibrary.resolveMuscles(
                                    ex.exercise.name,
                                    ex.exercise.targetMuscle
                                )
                                actualMap[primary] = (actualMap[primary] ?: 0.0) + done
                                if (includeIndirect) {
                                    secondary.forEach { sec ->
                                        actualMap[sec] = (actualMap[sec] ?: 0.0) + done * 0.5
                                    }
                                }
                            }
                        }
                    }
                }

                // Cross-cycle safe: match each date Mon..Sun individually against its active plan cycle
                val targetMap = mutableMapOf<MuscleGroup, Double>()
                weekDates.forEach { d ->
                    val iso = DateUtils.formatIso(d)
                    val cycleForDay = allCycles.firstOrNull { c ->
                        c.cycle.startDate <= iso && c.cycle.endDate >= iso
                    }
                    val planDay = cycleForDay?.days?.firstOrNull { it.day.dayOfWeek == d.dayOfWeek.value }
                    if (planDay != null && !planDay.day.isRestDay) {
                        planDay.exercises.forEach { pe ->
                            if (pe.type == ExerciseType.STRENGTH.name) {
                                val sets = pe.targetSets.toDouble()
                                val (primary, secondary) = ExerciseLibrary.resolveMuscles(
                                    pe.name,
                                    pe.targetMuscle
                                )
                                targetMap[primary] = (targetMap[primary] ?: 0.0) + sets
                                if (includeIndirect) {
                                    secondary.forEach { sec ->
                                        targetMap[sec] = (targetMap[sec] ?: 0.0) + sets * 0.5
                                    }
                                }
                            }
                        }
                    }
                }

                val allMuscles = (actualMap.keys + targetMap.keys).toSet()
                allMuscles.map { m ->
                    MuscleVolumeItem(
                        muscle = m.label,
                        actualSets = actualMap[m] ?: 0.0,
                        targetSets = targetMap[m] ?: 0.0
                    )
                }.sortedByDescending { maxOf(it.actualSets, it.targetSets) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Body Metrics & Sleep ---
    val allBodyMetrics: StateFlow<List<BodyMetricEntity>> = dbEpoch.flatMapLatest {
        bodyMetricRepository.observeAll()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedMetricType = MutableStateFlow(MetricType.WEIGHT)
    val selectedMetricType: StateFlow<MetricType> = _selectedMetricType.asStateFlow()

    private val _selectedCondition = MutableStateFlow(MetricType.WEIGHT.defaultCondition)
    val selectedCondition: StateFlow<MetricCondition> = _selectedCondition.asStateFlow()

    fun selectHeatmapViewMode(mode: HeatmapViewMode) {
        _heatmapViewMode.value = mode
    }

    fun shiftHeatmapMonth(deltaMonths: Long) {
        val currentMonth = YearMonth.from(today)
        val next = _selectedHeatmapMonth.value.plusMonths(deltaMonths)
        if (!next.isAfter(currentMonth)) {
            _selectedHeatmapMonth.value = next
        }
    }

    fun selectHeatmapDate(date: LocalDate) {
        _selectedHeatmapDate.value = if (_selectedHeatmapDate.value == date) null else date
    }

    fun selectExercise(name: String) {
        _selectedExerciseName.value = name
    }

    fun selectProgressMode(mode: ProgressMetricMode) {
        _progressMode.value = mode
    }

    fun selectVolumeCountMode(mode: VolumeCountMode) {
        _volumeCountMode.value = mode
    }

    fun selectMetricForChart(type: MetricType) {
        _selectedMetricType.value = type
        if (_selectedCondition.value !in type.supportedConditions) {
            _selectedCondition.value = type.defaultCondition
        }
    }

    fun selectCondition(condition: MetricCondition) {
        _selectedCondition.value = condition
    }

    fun logSingle(
        type: MetricType,
        value: Double,
        condition: MetricCondition,
        quality: SleepQuality? = null,
        note: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            bodyMetricRepository.logSingle(
                type = type,
                value = value,
                condition = condition,
                quality = quality,
                note = note,
                timestamp = timestamp
            )
        }
    }

    fun logBilateral(
        type: MetricType,
        left: Double?,
        right: Double?,
        condition: MetricCondition,
        note: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            bodyMetricRepository.logBilateral(type, left, right, condition, note, timestamp)
        }
    }

    fun logBatch(entries: List<BodyMetricEntity>) {
        viewModelScope.launch {
            bodyMetricRepository.insertBatch(entries)
        }
    }

    fun deleteMetric(id: Long) {
        viewModelScope.launch {
            bodyMetricRepository.deleteById(id)
        }
    }

    companion object {
        fun factory(
            workoutRepository: WorkoutRepository,
            planRepository: PlanRepository,
            bodyMetricRepository: BodyMetricRepository,
            dbEpoch: StateFlow<Int>
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StatsViewModel(workoutRepository, planRepository, bodyMetricRepository, dbEpoch) as T
            }
        }
    }
}
