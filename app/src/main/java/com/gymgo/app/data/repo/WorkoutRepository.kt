package com.gymgo.app.data.repo

import androidx.room.withTransaction
import com.gymgo.app.data.db.DailyHeatmapRow
import com.gymgo.app.data.db.ExerciseHistoryRow
import com.gymgo.app.data.db.GymGoDatabase
import com.gymgo.app.data.db.LoggedExerciseEntity
import com.gymgo.app.data.db.LoggedExerciseWithSets
import com.gymgo.app.data.db.LoggedSetEntity
import com.gymgo.app.data.db.PlanCycleWithDays
import com.gymgo.app.data.db.PlanDayWithExercises
import com.gymgo.app.data.db.WorkoutDao
import com.gymgo.app.data.db.WorkoutSessionEntity
import com.gymgo.app.data.db.WorkoutSessionWithDetails
import com.gymgo.app.data.model.AlternativeExercise
import com.gymgo.app.data.model.CardioPreset
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.data.model.decodeCardioPreset
import com.gymgo.app.data.model.decodeSetRestSeconds
import com.gymgo.app.data.model.encodeCardioPreset
import com.gymgo.app.domain.DateUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate

data class SetDraftUpdate(
    val setId: Long,
    val weightKg: Double?,
    val reps: Int?,
    val restSeconds: Int?
)

data class NewExerciseInput(
    val name: String,
    val type: ExerciseType,
    val targetMuscle: String = "",
    val targetSets: Int = 3,
    val repRange: String = "8-12",
    val targetRir: String = "2",
    val defaultWeightKg: Double? = null,
    val restSeconds: Int = 0, // 0 = use Settings defaultRestSeconds fallback
    val cue: String = "",
    val cardioPreset: CardioPreset? = null
)

class WorkoutRepository(
    private val dbProvider: () -> GymGoDatabase,
    private val planRepository: PlanRepository
) {
    private val db: GymGoDatabase get() = dbProvider()
    private val workoutDao: WorkoutDao get() = db.workoutDao()

    fun observeSessionByDate(date: LocalDate): Flow<WorkoutSessionWithDetails?> =
        workoutDao.observeSessionByDate(DateUtils.formatIso(date))

    suspend fun getSessionByDate(date: LocalDate): WorkoutSessionWithDetails? =
        workoutDao.getSessionByDate(DateUtils.formatIso(date))

    fun observeSessionsInRange(startDate: String, endDate: String): Flow<List<WorkoutSessionWithDetails>> =
        workoutDao.observeSessionsInRange(startDate, endDate)

    fun observeHeatmapData(startDate: String, endDate: String): Flow<List<DailyHeatmapRow>> =
        workoutDao.observeHeatmapData(startDate, endDate)

    fun observeDistinctStrengthExerciseNames(): Flow<List<String>> =
        workoutDao.observeDistinctStrengthExerciseNames()

    fun observeDistinctAllExerciseNames(): Flow<List<String>> =
        workoutDao.observeDistinctAllExerciseNames()

    suspend fun getLastSessionSummary(exerciseName: String, beforeDate: LocalDate): String? {
        val rows = workoutDao.getLastSessionSets(exerciseName, DateUtils.formatIso(beforeDate))
        if (rows.isEmpty()) return null
        val shortDate = DateUtils.parseIso(rows.first().date)?.let { DateUtils.formatShortMd(it) } ?: rows.first().date
        val setsText = rows.joinToString(", ") { r ->
            val w = r.weightKg?.let { DateUtils.formatWeight(it) } ?: "BW"
            val reps = r.reps?.toString() ?: "?"
            val rir = r.rir?.let { "@${DateUtils.formatNumber(it)}" } ?: ""
            "${w}×${reps}${rir}"
        }
        return "上次 $shortDate: $setsText"
    }

    fun observeLastSessionSummaries(
        exerciseNames: List<String>,
        beforeDate: LocalDate
    ): Flow<Map<String, String>> {
        val distinct = exerciseNames.distinct()
        if (distinct.isEmpty()) return flowOf(emptyMap())
        val beforeIso = DateUtils.formatIso(beforeDate)
        return workoutDao.observeCompletedSetsBeforeDate(distinct, beforeIso).map { rows ->
            val result = mutableMapOf<String, String>()
            rows.groupBy { it.exerciseName }.forEach { (name, allSets) ->
                val latestDate = allSets.firstOrNull()?.date ?: return@forEach
                val latestSets = allSets.takeWhile { it.date == latestDate }.sortedBy { it.setIndex }
                if (latestSets.isNotEmpty()) {
                    val shortDate = DateUtils.parseIso(latestDate)?.let { DateUtils.formatShortMd(it) } ?: latestDate
                    val setsText = latestSets.joinToString(", ") { r ->
                        val w = r.weightKg?.let { DateUtils.formatWeight(it) } ?: "BW"
                        val reps = r.reps?.toString() ?: "?"
                        val rir = r.rir?.let { "@${DateUtils.formatNumber(it)}" } ?: ""
                        "${w}×${reps}${rir}"
                    }
                    result[name] = "上次 $shortDate: $setsText"
                }
            }
            result
        }
    }

    fun observeExerciseHistory(exerciseName: String): Flow<List<ExerciseHistoryRow>> =
        workoutDao.observeExerciseHistory(exerciseName)

    /**
     * Ensures a WorkoutSession snapshot exists for [date] when there is a non-rest PlanDay.
     * Strictly decoupled from plan templates: mutating the returned session never touches plan tables.
     * Smart weight prefill priority:
     *   1) Last completed working-set weight for exact exercise name
     *   2) Plan preset defaultWeightKg
     *   3) null
     */
    suspend fun ensureSessionForTrainingDay(date: LocalDate): WorkoutSessionWithDetails? {
        val iso = DateUtils.formatIso(date)
        val existing = workoutDao.getSessionByDate(iso)
        if (existing != null) return existing

        val cycle = planRepository.getActiveCycleForDate(iso) ?: return null
        val planDay = cycle.days.firstOrNull { it.day.dayOfWeek == date.dayOfWeek.value } ?: return null
        if (planDay.day.isRestDay && planDay.exercises.isEmpty()) return null

        return createSessionFromPlanDay(iso, cycle, planDay)
    }

    suspend fun createAdHocSession(date: LocalDate, title: String = "自由训练"): Long {
        val iso = DateUtils.formatIso(date)
        val existing = workoutDao.getSessionByDate(iso)
        if (existing != null) return existing.session.id
        return workoutDao.insertSession(
            WorkoutSessionEntity(
                date = iso,
                title = title
            )
        )
    }

    private suspend fun createSessionFromPlanDay(
        isoDate: String,
        cycle: PlanCycleWithDays,
        planDay: PlanDayWithExercises
    ): WorkoutSessionWithDetails {
        val sessionId = db.withTransaction {
            val recheck = workoutDao.getSessionByDate(isoDate)
            if (recheck != null) return@withTransaction recheck.session.id

            val newSessionId = workoutDao.insertSession(
                WorkoutSessionEntity(
                    date = isoDate,
                    cycleId = cycle.cycle.id,
                    planDayId = planDay.day.id,
                    title = planDay.day.title
                )
            )
            val prevDateIso = DateUtils.formatIso(DateUtils.parseIso(isoDate)!!.minusDays(1))
            planDay.sortedExercises.forEachIndexed { idx, pe ->
                val loggedExId = workoutDao.insertLoggedExercise(
                    LoggedExerciseEntity(
                        sessionId = newSessionId,
                        planExerciseId = pe.id,
                        name = pe.name,
                        type = pe.type,
                        targetMuscle = pe.targetMuscle,
                        orderIndex = idx,
                        isSwapped = false,
                        cue = pe.cue,
                        repRange = pe.repRange,
                        targetRir = pe.targetRir,
                        restSeconds = pe.restSeconds,
                        setRestSecondsJson = pe.setRestSecondsJson,
                        cardioPresetJson = pe.cardioPresetJson,
                        alternativesJson = pe.alternativesJson
                    )
                )
                if (pe.type == ExerciseType.CARDIO.name) {
                    val preset = decodeCardioPreset(pe.cardioPresetJson)
                    workoutDao.insertLoggedSet(
                        LoggedSetEntity(
                            loggedExerciseId = loggedExId,
                            setIndex = 1,
                            durationSec = preset?.durationSec,
                            inclinePct = preset?.inclinePct,
                            speedKmh = preset?.speedKmh,
                            completed = false
                        )
                    )
                } else {
                    val prefillWeight = workoutDao.getLastCompletedWeight(pe.name, prevDateIso)
                        ?: pe.defaultWeightKg
                    val defaultReps = DateUtils.parseDefaultReps(pe.repRange)
                    val perSetRests = decodeSetRestSeconds(pe.setRestSecondsJson)
                    val sets = (1..pe.targetSets.coerceAtLeast(1)).map { setIdx ->
                        LoggedSetEntity(
                            loggedExerciseId = loggedExId,
                            setIndex = setIdx,
                            weightKg = prefillWeight,
                            reps = defaultReps,
                            restSeconds = perSetRests?.getOrNull(setIdx - 1)?.takeIf { it > 0 },
                            completed = false
                        )
                    }
                    workoutDao.insertLoggedSets(sets)
                }
            }
            newSessionId
        }
        return workoutDao.getSessionById(sessionId)!!
    }

    private suspend fun syncLaterUnstartedPrefills(
        exerciseName: String,
        editedDateIso: String,
        previousLastWeight: Double?
    ) {
        val newLastWeight = workoutDao.getLastCompletedWeight(exerciseName, editedDateIso)
        if (newLastWeight == previousLastWeight || newLastWeight == null) return
        val laterExercises = workoutDao.getUnstartedExercisesAfterDate(exerciseName, editedDateIso)
        for (later in laterExercises) {
            val latestBefore = workoutDao.getLatestCompletedDateBefore(exerciseName, later.date)
            if (latestBefore != null && latestBefore > editedDateIso) continue
            val sets = workoutDao.getSetsForExercise(later.id).filter { !it.isWarmup }
            if (sets.isNotEmpty() && sets.all { it.weightKg == previousLastWeight || it.weightKg == null }) {
                sets.forEach { s -> workoutDao.updateLoggedSet(s.copy(weightKg = newLastWeight)) }
            }
        }
    }

    suspend fun toggleSetCompleted(set: LoggedSetEntity): Boolean {
        return db.withTransaction {
            val meta = workoutDao.getExerciseMeta(set.loggedExerciseId)
            val prevWeight = meta?.let { workoutDao.getLastCompletedWeight(it.name, it.date) }
            val nowCompleted = !set.completed
            workoutDao.updateLoggedSet(
                set.copy(
                    completed = nowCompleted,
                    completedAt = if (nowCompleted) System.currentTimeMillis() else null
                )
            )
            if (meta != null && !set.isWarmup) {
                syncLaterUnstartedPrefills(meta.name, meta.date, prevWeight)
            }
            nowCompleted
        }
    }

    suspend fun updateSet(set: LoggedSetEntity) {
        workoutDao.updateLoggedSet(set)
    }

    suspend fun updateSetWeight(
        set: LoggedSetEntity,
        weightKg: Double?,
        applyToFollowingUncompleted: Boolean
    ) {
        db.withTransaction {
            workoutDao.updateLoggedSet(set.copy(weightKg = weightKg))
            if (applyToFollowingUncompleted) {
                val all = workoutDao.getSetsForExercise(set.loggedExerciseId)
                all.filter { it.setIndex > set.setIndex && !it.completed }.forEach { next ->
                    workoutDao.updateLoggedSet(next.copy(weightKg = weightKg))
                }
            }
        }
    }

    /**
     * Updates the shared working weight for an exercise (all uncompleted working sets,
     * or all working sets when [includeCompleted] is true or none remain uncompleted).
     */
    suspend fun updateExerciseWeight(
        loggedExerciseId: Long,
        weightKg: Double?,
        includeCompleted: Boolean = false
    ) {
        updateExerciseWeightAndReps(
            loggedExerciseId = loggedExerciseId,
            weightKg = weightKg,
            reps = null,
            updateRest = false,
            restSeconds = null,
            includeCompleted = includeCompleted
        )
    }

    suspend fun updateExerciseWeightAndReps(
        loggedExerciseId: Long,
        weightKg: Double?,
        reps: Int? = null,
        updateRest: Boolean = false,
        restSeconds: Int? = null,
        includeCompleted: Boolean = false
    ) {
        db.withTransaction {
            val meta = workoutDao.getExerciseMeta(loggedExerciseId)
            val prevWeight = meta?.let { workoutDao.getLastCompletedWeight(it.name, it.date) }
            val all = workoutDao.getSetsForExercise(loggedExerciseId)
            val targets = if (includeCompleted || all.none { !it.completed && !it.isWarmup }) {
                all.filter { !it.isWarmup }
            } else {
                all.filter { !it.completed && !it.isWarmup }
            }
            val normalizedRest = restSeconds?.takeIf { it > 0 }?.coerceIn(15, 600)
            targets.forEach { s ->
                workoutDao.updateLoggedSet(
                    s.copy(
                        weightKg = weightKg,
                        reps = reps ?: s.reps,
                        restSeconds = if (updateRest) normalizedRest else s.restSeconds
                    )
                )
            }
            if (meta != null) {
                syncLaterUnstartedPrefills(meta.name, meta.date, prevWeight)
            }
        }
    }

    /**
     * Atomically applies per-set draft edits (weight, reps, restSeconds) and optionally marks
     * [completeSetId] as completed (if not already completed). Returns the newly completed set
     * when it transitions from uncompleted to completed, or null otherwise.
     */
    suspend fun updateSetsAndOptionallyComplete(
        loggedExerciseId: Long,
        updates: List<SetDraftUpdate>,
        completeSetId: Long? = null
    ): LoggedSetEntity? {
        if (updates.isEmpty() && completeSetId == null) return null
        return db.withTransaction {
            val meta = workoutDao.getExerciseMeta(loggedExerciseId)
            val prevWeight = meta?.let { workoutDao.getLastCompletedWeight(it.name, it.date) }
            updates.forEach { u ->
                val existing = workoutDao.getSetById(u.setId) ?: return@forEach
                val normalizedRest = u.restSeconds?.takeIf { it > 0 }?.coerceIn(15, 600)
                workoutDao.updateLoggedSet(
                    existing.copy(
                        weightKg = u.weightKg,
                        reps = u.reps,
                        restSeconds = normalizedRest
                    )
                )
            }
            var newlyCompleted: LoggedSetEntity? = null
            if (completeSetId != null) {
                val target = workoutDao.getSetById(completeSetId)
                if (target != null && !target.completed) {
                    val updated = target.copy(
                        completed = true,
                        completedAt = System.currentTimeMillis()
                    )
                    workoutDao.updateLoggedSet(updated)
                    newlyCompleted = updated
                }
            }
            if (meta != null) {
                syncLaterUnstartedPrefills(meta.name, meta.date, prevWeight)
            }
            newlyCompleted
        }
    }

    suspend fun addSet(loggedExerciseId: Long) {
        val existing = workoutDao.getSetsForExercise(loggedExerciseId)
        val last = existing.lastOrNull()
        val nextIndex = (last?.setIndex ?: 0) + 1
        workoutDao.insertLoggedSet(
            LoggedSetEntity(
                loggedExerciseId = loggedExerciseId,
                setIndex = nextIndex,
                isWarmup = false,
                weightKg = last?.weightKg,
                reps = last?.reps,
                rir = null,
                completed = false
            )
        )
    }

    suspend fun deleteSet(set: LoggedSetEntity) {
        db.withTransaction {
            workoutDao.deleteLoggedSet(set)
            val remaining = workoutDao.getSetsForExercise(set.loggedExerciseId)
            remaining.forEachIndexed { idx, s ->
                if (s.setIndex != idx + 1) {
                    workoutDao.updateLoggedSet(s.copy(setIndex = idx + 1))
                }
            }
        }
    }

    suspend fun completeCardioSet(
        setId: Long,
        durationSec: Int,
        inclinePct: Double?,
        speedKmh: Double?,
        avgHr: Int?,
        markCompleted: Boolean = true
    ) {
        val existing = workoutDao.getSetById(setId) ?: return
        workoutDao.updateLoggedSet(
            existing.copy(
                durationSec = durationSec,
                inclinePct = inclinePct ?: existing.inclinePct,
                speedKmh = speedKmh ?: existing.speedKmh,
                avgHr = avgHr,
                completed = if (markCompleted) true else existing.completed,
                completedAt = if (markCompleted) System.currentTimeMillis() else existing.completedAt
            )
        )
    }

    suspend fun autoCompleteCardioTimer(setId: Long, plannedDurationSec: Int) {
        val existing = workoutDao.getSetById(setId) ?: return
        if (existing.completed) return
        workoutDao.updateLoggedSet(
            existing.copy(
                durationSec = plannedDurationSec,
                completed = true,
                completedAt = System.currentTimeMillis()
            )
        )
    }

    /**
     * Inserts a new exercise into the session for [date].
     * If [insertAtIndex] is null, inserts right after the last started exercise
     * (top of the unstarted zone), per linear insertion specification.
     */
    suspend fun insertExercise(
        date: LocalDate,
        input: NewExerciseInput,
        insertAtIndex: Int? = null
    ) {
        val iso = DateUtils.formatIso(date)
        val prevDateIso = DateUtils.formatIso(date.minusDays(1))
        db.withTransaction {
            val session = workoutDao.getSessionByDate(iso)
            val sessionId = session?.session?.id ?: workoutDao.insertSession(
                WorkoutSessionEntity(
                    date = iso,
                    title = "自由训练"
                )
            )
            val current = workoutDao.getSessionById(sessionId)?.sortedExercises ?: emptyList()
            val targetIdx = insertAtIndex?.coerceIn(0, current.size) ?: run {
                val lastStarted = current.indexOfLast { it.isStarted }
                if (lastStarted < 0) 0 else lastStarted + 1
            }

            // Shift subsequent exercises
            val toShift = current.drop(targetIdx).mapIndexed { offset, item ->
                item.exercise.copy(orderIndex = targetIdx + offset + 1)
            }
            if (toShift.isNotEmpty()) {
                workoutDao.updateLoggedExercises(toShift)
            }

            val newExId = workoutDao.insertLoggedExercise(
                LoggedExerciseEntity(
                    sessionId = sessionId,
                    planExerciseId = null, // ad-hoc
                    name = input.name.trim(),
                    type = input.type.name,
                    targetMuscle = input.targetMuscle.trim(),
                    orderIndex = targetIdx,
                    isSwapped = false,
                    cue = input.cue.trim(),
                    repRange = input.repRange.trim(),
                    targetRir = input.targetRir.trim(),
                    restSeconds = input.restSeconds.takeIf { it > 0 }?.coerceIn(15, 600) ?: 0,
                    cardioPresetJson = encodeCardioPreset(input.cardioPreset)
                )
            )

            if (input.type == ExerciseType.CARDIO) {
                val preset = input.cardioPreset ?: CardioPreset()
                workoutDao.insertLoggedSet(
                    LoggedSetEntity(
                        loggedExerciseId = newExId,
                        setIndex = 1,
                        durationSec = preset.durationSec,
                        inclinePct = preset.inclinePct,
                        speedKmh = preset.speedKmh,
                        completed = false
                    )
                )
            } else {
                val prefillWeight = workoutDao.getLastCompletedWeight(input.name.trim(), prevDateIso)
                    ?: input.defaultWeightKg
                val defaultReps = DateUtils.parseDefaultReps(input.repRange)
                val sets = (1..input.targetSets.coerceAtLeast(1)).map { idx ->
                    LoggedSetEntity(
                        loggedExerciseId = newExId,
                        setIndex = idx,
                        weightKg = prefillWeight,
                        reps = defaultReps,
                        completed = false
                    )
                }
                workoutDao.insertLoggedSets(sets)
            }
        }
    }

    suspend fun updateExercise(
        exercise: LoggedExerciseEntity,
        name: String,
        targetMuscle: String,
        repRange: String,
        targetRir: String,
        restSeconds: Int,
        cue: String
    ) {
        workoutDao.updateLoggedExercise(
            exercise.copy(
                name = name.trim(),
                targetMuscle = targetMuscle.trim(),
                repRange = repRange.trim(),
                targetRir = targetRir.trim(),
                restSeconds = restSeconds.takeIf { it > 0 }?.coerceIn(15, 600) ?: 0,
                cue = cue.trim()
            )
        )
    }

    suspend fun swapExercise(
        date: LocalDate,
        item: LoggedExerciseWithSets,
        alternative: AlternativeExercise
    ) {
        val prevDateIso = DateUtils.formatIso(date.minusDays(1))
        val prefillWeight = workoutDao.getLastCompletedWeight(alternative.name, prevDateIso)
            ?: alternative.defaultWeightKg
        val newRepRange = alternative.repRange?.takeIf { it.isNotBlank() } ?: item.exercise.repRange
        val newReps = DateUtils.parseDefaultReps(newRepRange)
        db.withTransaction {
            workoutDao.updateLoggedExercise(
                item.exercise.copy(
                    name = alternative.name.trim(),
                    targetMuscle = alternative.targetMuscle.ifBlank { item.exercise.targetMuscle },
                    repRange = newRepRange,
                    cue = alternative.cue.ifBlank { item.exercise.cue },
                    isSwapped = true
                )
            )
            // Update only uncompleted sets with the swapped exercise's prefill weight/reps
            item.sets.filter { !it.completed }.forEach { s ->
                workoutDao.updateLoggedSet(
                    s.copy(
                        weightKg = prefillWeight ?: s.weightKg,
                        reps = newReps ?: s.reps
                    )
                )
            }
        }
    }

    suspend fun deleteExercise(item: LoggedExerciseWithSets) {
        db.withTransaction {
            workoutDao.deleteLoggedExerciseById(item.exercise.id)
            val remaining = workoutDao.getExercisesForSession(item.exercise.sessionId)
            val reindexed = remaining.mapIndexedNotNull { idx, ex ->
                if (ex.orderIndex != idx) ex.copy(orderIndex = idx) else null
            }
            if (reindexed.isNotEmpty()) {
                workoutDao.updateLoggedExercises(reindexed)
            }
        }
    }

    suspend fun restoreExercise(snapshot: LoggedExerciseWithSets) {
        db.withTransaction {
            val existing = workoutDao.getExercisesForSession(snapshot.exercise.sessionId)
            val insertAt = snapshot.exercise.orderIndex.coerceIn(0, existing.size)
            val shifted = existing.drop(insertAt).mapIndexed { offset, ex ->
                ex.copy(orderIndex = insertAt + offset + 1)
            }
            if (shifted.isNotEmpty()) {
                workoutDao.updateLoggedExercises(shifted)
            }
            val newExId = workoutDao.insertLoggedExercise(
                snapshot.exercise.copy(id = 0L, orderIndex = insertAt)
            )
            val sets = snapshot.sortedSets.map { it.copy(id = 0L, loggedExerciseId = newExId) }
            if (sets.isNotEmpty()) {
                workoutDao.insertLoggedSets(sets)
            }
        }
    }

    suspend fun reorderExercises(sessionId: Long, orderedExerciseIds: List<Long>) {
        db.withTransaction {
            val existing = workoutDao.getExercisesForSession(sessionId).associateBy { it.id }
            val updated = orderedExerciseIds.mapIndexedNotNull { idx, id ->
                val ex = existing[id] ?: return@mapIndexedNotNull null
                if (ex.orderIndex != idx) ex.copy(orderIndex = idx) else null
            }
            if (updated.isNotEmpty()) {
                workoutDao.updateLoggedExercises(updated)
            }
        }
    }

    suspend fun updateSessionNote(date: LocalDate, note: String) {
        val iso = DateUtils.formatIso(date)
        val existing = workoutDao.getSessionByDate(iso)
        if (existing != null) {
            if (existing.session.note != note) {
                workoutDao.updateSession(existing.session.copy(note = note))
            }
        } else if (note.isNotBlank()) {
            workoutDao.insertSession(
                WorkoutSessionEntity(
                    date = iso,
                    title = "休息日记录",
                    note = note
                )
            )
        }
    }

    suspend fun finishSession(session: WorkoutSessionEntity) {
        workoutDao.updateSession(session.copy(finishedAt = System.currentTimeMillis()))
    }
}
