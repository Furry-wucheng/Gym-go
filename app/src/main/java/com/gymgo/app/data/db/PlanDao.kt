package com.gymgo.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Query("SELECT * FROM plan_cycles ORDER BY startDate DESC, createdAt DESC")
    fun observeAllCycles(): Flow<List<PlanCycleEntity>>

    @Transaction
    @Query("SELECT * FROM plan_cycles ORDER BY startDate DESC, createdAt DESC")
    fun observeAllCyclesWithDays(): Flow<List<PlanCycleWithDays>>

    @Query("SELECT * FROM plan_cycles ORDER BY startDate DESC, createdAt DESC")
    suspend fun getAllCycles(): List<PlanCycleEntity>

    @Query("SELECT * FROM plan_days")
    suspend fun getAllDays(): List<PlanDayEntity>

    @Query("SELECT * FROM plan_exercises")
    suspend fun getAllExercises(): List<PlanExerciseEntity>

    @Transaction
    @Query("SELECT * FROM plan_cycles WHERE id = :cycleId")
    suspend fun getCycleWithDays(cycleId: Long): PlanCycleWithDays?

    @Transaction
    @Query("SELECT * FROM plan_cycles WHERE startDate <= :isoDate AND endDate >= :isoDate ORDER BY createdAt DESC LIMIT 1")
    suspend fun getActiveCycleForDate(isoDate: String): PlanCycleWithDays?

    @Transaction
    @Query("SELECT * FROM plan_cycles WHERE startDate <= :isoDate AND endDate >= :isoDate ORDER BY createdAt DESC LIMIT 1")
    fun observeActiveCycleForDate(isoDate: String): Flow<PlanCycleWithDays?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCycle(cycle: PlanCycleEntity): Long

    @Update
    suspend fun updateCycle(cycle: PlanCycleEntity)

    @Delete
    suspend fun deleteCycle(cycle: PlanCycleEntity)

    @Query("DELETE FROM plan_cycles WHERE id = :cycleId")
    suspend fun deleteCycleById(cycleId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDay(day: PlanDayEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDays(days: List<PlanDayEntity>): List<Long>

    @Query("DELETE FROM plan_days WHERE cycleId = :cycleId")
    suspend fun deleteDaysForCycle(cycleId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(exercise: PlanExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercises(exercises: List<PlanExerciseEntity>): List<Long>

    @Query("DELETE FROM plan_cycles")
    suspend fun deleteAllCycles()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCyclesRaw(cycles: List<PlanCycleEntity>)
}
