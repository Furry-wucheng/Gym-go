package com.gymgo.app.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
    isLenient = true
    coerceInputValues = true
}

val CompactJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    prettyPrint = false
    isLenient = true
    coerceInputValues = true
}

@Serializable
data class CardioPreset(
    val durationSec: Int = 1800,
    val inclinePct: Double? = null,
    val speedKmh: Double? = null,
    val targetHrHint: String = ""
)

@Serializable
data class AlternativeExercise(
    val name: String,
    val targetMuscle: String = "",
    val repRange: String? = null,
    val defaultWeightKg: Double? = null,
    val cue: String = ""
)

// --- Plan Import / Export DTOs ---

@Serializable
data class PlanCycleJson(
    val title: String,
    val desc: String = "",
    val startDate: String,
    val endDate: String,
    val days: List<PlanDayJson> = emptyList()
)

@Serializable
data class PlanDayJson(
    val dayOfWeek: Int, // 1 (Mon) .. 7 (Sun)
    val title: String,
    val summary: String = "",
    val isRestDay: Boolean = false,
    val exercises: List<PlanExerciseJson> = emptyList()
)

@Serializable
data class PlanExerciseJson(
    val name: String,
    val type: String = ExerciseType.STRENGTH.name,
    val targetMuscle: String = "",
    val targetSets: Int = 3,
    val repRange: String = "8-12",
    val targetRir: String = "2",
    val defaultWeightKg: Double? = null,
    val restSeconds: Int? = null,
    val setRestSeconds: List<Int>? = null,
    val cardioPreset: CardioPreset? = null,
    val cue: String = "",
    val alternatives: List<AlternativeExercise> = emptyList()
)

// --- Full Backup DTOs ---

@Serializable
data class FullBackupJson(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val fitnessGoal: String? = null,
    val planCycles: List<PlanCycleBackup> = emptyList(),
    val planDays: List<PlanDayBackup> = emptyList(),
    val planExercises: List<PlanExerciseBackup> = emptyList(),
    val workoutSessions: List<WorkoutSessionBackup> = emptyList(),
    val loggedExercises: List<LoggedExerciseBackup> = emptyList(),
    val loggedSets: List<LoggedSetBackup> = emptyList(),
    val bodyMetrics: List<BodyMetricBackup> = emptyList()
)

@Serializable
data class PlanCycleBackup(
    val id: Long,
    val title: String,
    val desc: String,
    val startDate: String,
    val endDate: String,
    val createdAt: Long
)

@Serializable
data class PlanDayBackup(
    val id: Long,
    val cycleId: Long,
    val dayOfWeek: Int,
    val title: String,
    val summary: String,
    val isRestDay: Boolean
)

@Serializable
data class PlanExerciseBackup(
    val id: Long,
    val planDayId: Long,
    val orderIndex: Int,
    val name: String,
    val type: String,
    val targetMuscle: String,
    val targetSets: Int,
    val repRange: String,
    val targetRir: String,
    val defaultWeightKg: Double? = null,
    val restSeconds: Int,
    val setRestSecondsJson: String? = null,
    val cardioPresetJson: String? = null,
    val cue: String,
    val alternativesJson: String? = null
)

@Serializable
data class WorkoutSessionBackup(
    val id: Long,
    val date: String,
    val cycleId: Long? = null,
    val planDayId: Long? = null,
    val title: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val note: String
)

@Serializable
data class LoggedExerciseBackup(
    val id: Long,
    val sessionId: Long,
    val planExerciseId: Long? = null,
    val name: String,
    val type: String,
    val targetMuscle: String,
    val orderIndex: Int,
    val isSwapped: Boolean,
    val note: String,
    val cue: String = "",
    val repRange: String = "",
    val targetRir: String = "",
    val restSeconds: Int = 0,
    val setRestSecondsJson: String? = null,
    val cardioPresetJson: String? = null,
    val alternativesJson: String? = null
)

@Serializable
data class LoggedSetBackup(
    val id: Long,
    val loggedExerciseId: Long,
    val setIndex: Int,
    val isWarmup: Boolean,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val rir: Double? = null,
    val restSeconds: Int? = null,
    val durationSec: Int? = null,
    val inclinePct: Double? = null,
    val speedKmh: Double? = null,
    val avgHr: Int? = null,
    val completed: Boolean,
    val completedAt: Long? = null
)

@Serializable
data class BodyMetricBackup(
    val id: Long,
    val timestamp: Long,
    val metricType: String,
    val side: String,
    val condition: String,
    val value: Double,
    val quality: String? = null,
    val note: String
)

// --- AI Review Export DTOs ---

@Serializable
data class AiReviewPackageJson(
    val note: String = "以下为上一阶段的实际计划与执行记录，仅供复盘与制定下一阶段新计划参考。",
    val rangeStart: String,
    val rangeEnd: String,
    val generatedAt: String,
    val fitnessGoal: String = "",
    val activePlan: AiPlanSummary? = null,
    val activePlanJson: PlanCycleJson? = null,
    val adherence: AiAdherenceSummary,
    val sessions: List<AiSessionSummary>,
    val bodyMetrics: AiBodySummary
)

@Serializable
data class AiPlanSummary(
    val title: String,
    val startDate: String,
    val endDate: String,
    val desc: String
)

@Serializable
data class AiAdherenceSummary(
    val plannedTrainingDays: Int,
    val completedTrainingDays: Int,
    val missedDates: List<String>,
    val extraSessions: List<String>,
    val swappedExercises: List<String>,
    val adHocAddedExercises: List<String>
)

@Serializable
data class AiSessionSummary(
    val date: String,
    val title: String,
    val note: String,
    val strength: List<AiStrengthExercise>,
    val cardio: List<AiCardioExercise>
)

@Serializable
data class AiStrengthExercise(
    val name: String,
    val targetMuscle: String,
    val isSwapped: Boolean,
    val isAdded: Boolean,
    val plannedRef: String? = null,
    val repRange: String = "",
    val weightBasis: String? = null,
    val note: String = "",
    val sets: List<String>
)

@Serializable
data class AiCardioExercise(
    val name: String,
    val plannedRef: String? = null,
    val durationSec: Int?,
    val inclinePct: Double?,
    val speedKmh: Double?,
    val avgHr: Int?,
    val note: String = "",
    val completed: Boolean
)

@Serializable
data class AiMetricPoint(
    val date: String,
    val value: Double,
    val deltaFromPrev: Double? = null,
    val quality: String? = null,
    val note: String = ""
)

@Serializable
data class AiSleepSummary(
    val avgHours: Double,
    val prevPeriodAvgHours: Double? = null,
    val deltaHours: Double? = null,
    val minHours: Double,
    val maxHours: Double,
    val records: List<AiMetricPoint> = emptyList()
)

@Serializable
data class AiBodySummary(
    val weight7DayAvgStart: Double?,
    val weight7DayAvgEnd: Double?,
    val weight7DayAvgDelta: Double?,
    val weight7DayAvgBaselineDate: String? = null,
    val weight7DayAvgEndDate: String? = null,
    val weight7DayAvgBaselineFromPreRange: Boolean = false,
    val weight7DayAvgSeries: List<AiMetricPoint> = emptyList(),
    val avgSleepHours: Double?,
    val sleepSummary: AiSleepSummary? = null,
    val measurements: List<AiMetricChange>
)

@Serializable
data class AiMetricChange(
    val metric: String,
    val side: String,
    val condition: String,
    val unit: String,
    val startDate: String,
    val startValue: Double,
    val endDate: String,
    val endValue: Double,
    val delta: Double,
    val hasInRangeData: Boolean = true,
    val baselineFromPreRange: Boolean = false,
    val points: List<AiMetricPoint> = emptyList()
)

fun decodeCardioPreset(json: String?): CardioPreset? =
    json?.takeIf { it.isNotBlank() }?.let {
        runCatching { AppJson.decodeFromString<CardioPreset>(it) }.getOrNull()
    }

fun encodeCardioPreset(preset: CardioPreset?): String? =
    preset?.let { CompactJson.encodeToString(it) }

fun decodeAlternatives(json: String?): List<AlternativeExercise> =
    json?.takeIf { it.isNotBlank() }?.let {
        runCatching { AppJson.decodeFromString<List<AlternativeExercise>>(it) }.getOrDefault(emptyList())
    } ?: emptyList()

fun encodeAlternatives(list: List<AlternativeExercise>): String? =
    list.takeIf { it.isNotEmpty() }?.let { CompactJson.encodeToString(it) }

fun decodeSetRestSeconds(json: String?): List<Int>? =
    json?.takeIf { it.isNotBlank() }?.let {
        runCatching { AppJson.decodeFromString<List<Int>>(it) }.getOrNull()
    }

fun encodeSetRestSeconds(list: List<Int>?): String? =
    list?.takeIf { it.any { s -> s > 0 } }?.let { CompactJson.encodeToString(it) }
