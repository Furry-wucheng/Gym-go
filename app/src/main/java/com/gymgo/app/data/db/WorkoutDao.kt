package com.gymgo.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class DailyHeatmapRow(
    val date: String,
    val strengthSets: Int,
    val cardioSets: Int
)

data class ExerciseHistoryRow(
    val date: String,
    val weightKg: Double?,
    val reps: Int?,
    val isWarmup: Boolean
)

data class LastSessionSetRow(
    val date: String,
    val weightKg: Double?,
    val reps: Int?,
    val rir: Double?
)

data class LastSessionSetNamedRow(
    val exerciseName: String,
    val date: String,
    val weightKg: Double?,
    val reps: Int?,
    val rir: Double?,
    val setIndex: Int
)

data class LoggedExerciseMetaRow(
    val id: Long,
    val name: String,
    val date: String
)

@Dao
interface WorkoutDao {
    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE date = :isoDate LIMIT 1")
    fun observeSessionByDate(isoDate: String): Flow<WorkoutSessionWithDetails?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE date = :isoDate LIMIT 1")
    suspend fun getSessionByDate(isoDate: String): WorkoutSessionWithDetails?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): WorkoutSessionWithDetails?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC")
    suspend fun getSessionsInRange(startDate: String, endDate: String): List<WorkoutSessionWithDetails>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC")
    fun observeSessionsInRange(startDate: String, endDate: String): Flow<List<WorkoutSessionWithDetails>>

    @Query("SELECT * FROM workout_sessions ORDER BY date ASC")
    suspend fun getAllSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM logged_exercises ORDER BY id ASC")
    suspend fun getAllLoggedExercises(): List<LoggedExerciseEntity>

    @Query("SELECT * FROM logged_sets ORDER BY id ASC")
    suspend fun getAllLoggedSets(): List<LoggedSetEntity>

    /**
     * Finds the most recent completed non-null weight for an exact exercise name.
     * Excludes warmup sets if a working set exists; falls back to any completed set.
     */
    @Query(
        """
        SELECT ls.weightKg FROM logged_sets ls
        INNER JOIN logged_exercises le ON ls.loggedExerciseId = le.id
        INNER JOIN workout_sessions ws ON le.sessionId = ws.id
        WHERE le.name = :exerciseName
          AND ls.completed = 1
          AND ls.weightKg IS NOT NULL
          AND ls.isWarmup = 0
          AND ws.date <= :beforeOrOnDate
        ORDER BY ws.date DESC, COALESCE(ls.completedAt, 0) DESC, ls.setIndex DESC
        LIMIT 1
        """
    )
    suspend fun getLastCompletedWeight(exerciseName: String, beforeOrOnDate: String): Double?

    @Query(
        """
        SELECT ws.date AS date,
               SUM(CASE WHEN le.type = 'STRENGTH' AND ls.completed = 1 AND ls.isWarmup = 0 THEN 1 ELSE 0 END) AS strengthSets,
               SUM(CASE WHEN le.type = 'CARDIO' AND ls.completed = 1 THEN 1 ELSE 0 END) AS cardioSets
        FROM workout_sessions ws
        LEFT JOIN logged_exercises le ON le.sessionId = ws.id
        LEFT JOIN logged_sets ls ON ls.loggedExerciseId = le.id
        WHERE ws.date >= :startDate AND ws.date <= :endDate
        GROUP BY ws.date
        """
    )
    fun observeHeatmapData(startDate: String, endDate: String): Flow<List<DailyHeatmapRow>>

    @Query(
        """
        SELECT ws.date AS date, ls.weightKg AS weightKg, ls.reps AS reps, ls.rir AS rir
        FROM logged_sets ls
        INNER JOIN logged_exercises le ON ls.loggedExerciseId = le.id
        INNER JOIN workout_sessions ws ON le.sessionId = ws.id
        WHERE le.name = :exerciseName
          AND ls.completed = 1
          AND ls.isWarmup = 0
          AND ws.date = (
              SELECT MAX(ws2.date)
              FROM logged_sets ls2
              INNER JOIN logged_exercises le2 ON ls2.loggedExerciseId = le2.id
              INNER JOIN workout_sessions ws2 ON le2.sessionId = ws2.id
              WHERE le2.name = :exerciseName
                AND ls2.completed = 1
                AND ls2.isWarmup = 0
                AND ws2.date < :beforeDate
          )
        ORDER BY ls.setIndex ASC
        """
    )
    suspend fun getLastSessionSets(exerciseName: String, beforeDate: String): List<LastSessionSetRow>

    @Query(
        """
        SELECT le.name AS exerciseName, ws.date AS date, ls.weightKg AS weightKg,
               ls.reps AS reps, ls.rir AS rir, ls.setIndex AS setIndex
        FROM logged_sets ls
        INNER JOIN logged_exercises le ON ls.loggedExerciseId = le.id
        INNER JOIN workout_sessions ws ON le.sessionId = ws.id
        WHERE le.name IN (:exerciseNames)
          AND ls.completed = 1
          AND ls.isWarmup = 0
          AND ws.date < :beforeDate
        ORDER BY le.name ASC, ws.date DESC, ls.setIndex ASC
        """
    )
    fun observeCompletedSetsBeforeDate(
        exerciseNames: List<String>,
        beforeDate: String
    ): Flow<List<LastSessionSetNamedRow>>

    @Query(
        """
        SELECT le.id AS id, le.name AS name, ws.date AS date
        FROM logged_exercises le
        INNER JOIN workout_sessions ws ON le.sessionId = ws.id
        WHERE le.id = :loggedExerciseId
        LIMIT 1
        """
    )
    suspend fun getExerciseMeta(loggedExerciseId: Long): LoggedExerciseMetaRow?

    @Query(
        """
        SELECT le.id AS id, le.name AS name, ws.date AS date
        FROM logged_exercises le
        INNER JOIN workout_sessions ws ON le.sessionId = ws.id
        WHERE le.name = :exerciseName
          AND ws.date > :afterDate
          AND NOT EXISTS (
              SELECT 1 FROM logged_sets ls
              WHERE ls.loggedExerciseId = le.id AND ls.completed = 1
          )
        ORDER BY ws.date ASC
        """
    )
    suspend fun getUnstartedExercisesAfterDate(
        exerciseName: String,
        afterDate: String
    ): List<LoggedExerciseMetaRow>

    @Query(
        """
        SELECT MAX(ws.date)
        FROM logged_sets ls
        INNER JOIN logged_exercises le ON ls.loggedExerciseId = le.id
        INNER JOIN workout_sessions ws ON le.sessionId = ws.id
        WHERE le.name = :exerciseName
          AND ls.completed = 1
          AND ls.isWarmup = 0
          AND ws.date < :beforeDate
        """
    )
    suspend fun getLatestCompletedDateBefore(exerciseName: String, beforeDate: String): String?

    @Query("SELECT DISTINCT name FROM logged_exercises ORDER BY name ASC")
    fun observeDistinctAllExerciseNames(): Flow<List<String>>

    @Query(
        """
        SELECT DISTINCT le.name FROM logged_exercises le
        INNER JOIN logged_sets ls ON ls.loggedExerciseId = le.id
        WHERE le.type = 'STRENGTH' AND ls.completed = 1
        ORDER BY le.name ASC
        """
    )
    fun observeDistinctStrengthExerciseNames(): Flow<List<String>>

    @Query(
        """
        SELECT ws.date AS date, ls.weightKg AS weightKg, ls.reps AS reps, ls.isWarmup AS isWarmup
        FROM logged_sets ls
        INNER JOIN logged_exercises le ON ls.loggedExerciseId = le.id
        INNER JOIN workout_sessions ws ON le.sessionId = ws.id
        WHERE le.name = :exerciseName
          AND le.type = 'STRENGTH'
          AND ls.completed = 1
          AND ls.isWarmup = 0
        ORDER BY ws.date ASC, ls.setIndex ASC
        """
    )
    fun observeExerciseHistory(exerciseName: String): Flow<List<ExerciseHistoryRow>>

    @Query("SELECT * FROM logged_sets WHERE id = :setId LIMIT 1")
    suspend fun getSetById(setId: Long): LoggedSetEntity?

    @Query("SELECT * FROM logged_sets WHERE loggedExerciseId = :exerciseId ORDER BY setIndex ASC")
    suspend fun getSetsForExercise(exerciseId: Long): List<LoggedSetEntity>

    @Query("SELECT * FROM logged_exercises WHERE sessionId = :sessionId ORDER BY orderIndex ASC")
    suspend fun getExercisesForSession(sessionId: Long): List<LoggedExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedExercise(exercise: LoggedExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedExercises(exercises: List<LoggedExerciseEntity>): List<Long>

    @Update
    suspend fun updateLoggedExercise(exercise: LoggedExerciseEntity)

    @Update
    suspend fun updateLoggedExercises(exercises: List<LoggedExerciseEntity>)

    @Delete
    suspend fun deleteLoggedExercise(exercise: LoggedExerciseEntity)

    @Query("DELETE FROM logged_exercises WHERE id = :exerciseId")
    suspend fun deleteLoggedExerciseById(exerciseId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedSet(set: LoggedSetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedSets(sets: List<LoggedSetEntity>): List<Long>

    @Update
    suspend fun updateLoggedSet(set: LoggedSetEntity)

    @Delete
    suspend fun deleteLoggedSet(set: LoggedSetEntity)

    @Query("DELETE FROM workout_sessions")
    suspend fun deleteAllSessions()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionsRaw(sessions: List<WorkoutSessionEntity>)
}
