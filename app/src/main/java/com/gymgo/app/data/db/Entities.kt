package com.gymgo.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "plan_cycles")
data class PlanCycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    @ColumnInfo(name = "desc") val desc: String = "",
    val startDate: String, // ISO yyyy-MM-dd
    val endDate: String,   // ISO yyyy-MM-dd
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "plan_days",
    foreignKeys = [
        ForeignKey(
            entity = PlanCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["cycleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["cycleId"]),
        Index(value = ["cycleId", "dayOfWeek"], unique = true)
    ]
)
data class PlanDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cycleId: Long,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val title: String,
    val summary: String = "",
    val isRestDay: Boolean = false
)

@Entity(
    tableName = "plan_exercises",
    foreignKeys = [
        ForeignKey(
            entity = PlanDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["planDayId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["planDayId"]),
        Index(value = ["planDayId", "orderIndex"])
    ]
)
data class PlanExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val planDayId: Long,
    val orderIndex: Int,
    val name: String,
    val type: String, // STRENGTH / CARDIO
    val targetMuscle: String = "",
    val targetSets: Int = 3,
    val repRange: String = "8-12",
    val targetRir: String = "2",
    val defaultWeightKg: Double? = null,
    val restSeconds: Int = 0, // <= 0 means fall back to Settings defaultRestSeconds
    val setRestSecondsJson: String? = null, // Optional JSON int array [180, 150, 120]
    val cardioPresetJson: String? = null,
    val cue: String = "",
    val alternativesJson: String? = null
)

@Entity(
    tableName = "workout_sessions",
    indices = [
        Index(value = ["date"], unique = true)
    ]
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val date: String, // ISO yyyy-MM-dd
    val cycleId: Long? = null,
    val planDayId: Long? = null,
    val title: String,
    val startedAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null,
    val note: String = ""
)

@Entity(
    tableName = "logged_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["name"])
    ]
)
data class LoggedExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val planExerciseId: Long? = null,
    val name: String,
    val type: String, // STRENGTH / CARDIO
    val targetMuscle: String = "",
    val orderIndex: Int,
    val isSwapped: Boolean = false,
    val note: String = "",
    // Snapshot metadata copied from plan so sessions remain 100% decoupled even if plan changes/deletes
    val cue: String = "",
    val repRange: String = "",
    val targetRir: String = "",
    val restSeconds: Int = 0, // <= 0 means fall back to Settings defaultRestSeconds
    val setRestSecondsJson: String? = null,
    val cardioPresetJson: String? = null,
    val alternativesJson: String? = null
)

@Entity(
    tableName = "logged_sets",
    foreignKeys = [
        ForeignKey(
            entity = LoggedExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["loggedExerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["loggedExerciseId"])
    ]
)
data class LoggedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val loggedExerciseId: Long,
    val setIndex: Int,
    val isWarmup: Boolean = false,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val rir: Double? = null,
    val restSeconds: Int? = null, // Optional per-set override; null falls back to exercise -> default
    val durationSec: Int? = null,
    val inclinePct: Double? = null,
    val speedKmh: Double? = null,
    val avgHr: Int? = null,
    val completed: Boolean = false,
    val completedAt: Long? = null
)

@Entity(
    tableName = "body_metrics",
    indices = [
        Index(value = ["metricType", "timestamp"])
    ]
)
data class BodyMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long,
    val metricType: String, // WEIGHT / WAIST / ARM / CHEST / FOREARM / THIGH / CALF / SLEEP
    val side: String = "NONE", // NONE / LEFT / RIGHT
    val condition: String = "NONE", // NONE / FASTED / NON_FASTED / RELAXED / FLEXED / PUMPED
    val value: Double,
    val quality: String? = null, // POOR / FAIR / GOOD (for SLEEP)
    val note: String = ""
)

// --- Room Relations ---

data class PlanDayWithExercises(
    @Embedded val day: PlanDayEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "planDayId"
    )
    val exercises: List<PlanExerciseEntity>
) {
    val sortedExercises: List<PlanExerciseEntity>
        get() = exercises.sortedBy { it.orderIndex }
}

data class PlanCycleWithDays(
    @Embedded val cycle: PlanCycleEntity,
    @Relation(
        entity = PlanDayEntity::class,
        parentColumn = "id",
        entityColumn = "cycleId"
    )
    val days: List<PlanDayWithExercises>
) {
    val sortedDays: List<PlanDayWithExercises>
        get() = days.sortedBy { it.day.dayOfWeek }
}

data class LoggedExerciseWithSets(
    @Embedded val exercise: LoggedExerciseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "loggedExerciseId"
    )
    val sets: List<LoggedSetEntity>
) {
    val sortedSets: List<LoggedSetEntity>
        get() = sets.sortedBy { it.setIndex }

    val isStarted: Boolean
        get() = sets.any { it.completed }
}

data class WorkoutSessionWithDetails(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(
        entity = LoggedExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val exercises: List<LoggedExerciseWithSets>
) {
    val sortedExercises: List<LoggedExerciseWithSets>
        get() = exercises.sortedBy { it.exercise.orderIndex }
}
