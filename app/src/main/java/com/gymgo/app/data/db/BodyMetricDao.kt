package com.gymgo.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyMetricDao {
    @Query("SELECT * FROM body_metrics ORDER BY timestamp DESC")
    fun observeAllMetrics(): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metrics ORDER BY timestamp ASC")
    suspend fun getAllMetrics(): List<BodyMetricEntity>

    @Query("SELECT * FROM body_metrics WHERE metricType = :metricType ORDER BY timestamp ASC")
    fun observeByType(metricType: String): Flow<List<BodyMetricEntity>>

    @Query(
        """
        SELECT * FROM body_metrics
        WHERE metricType = :metricType AND condition = :condition
        ORDER BY timestamp ASC
        """
    )
    fun observeByTypeAndCondition(metricType: String, condition: String): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metrics WHERE timestamp >= :startMillis AND timestamp <= :endMillis ORDER BY timestamp ASC")
    suspend fun getMetricsInRange(startMillis: Long, endMillis: Long): List<BodyMetricEntity>

    @Query("SELECT * FROM body_metrics WHERE metricType = :metricType AND timestamp >= :startMillis AND timestamp <= :endMillis ORDER BY timestamp ASC")
    suspend fun getMetricsByTypeInRange(metricType: String, startMillis: Long, endMillis: Long): List<BodyMetricEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(metric: BodyMetricEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(metrics: List<BodyMetricEntity>)

    @Update
    suspend fun update(metric: BodyMetricEntity)

    @Delete
    suspend fun delete(metric: BodyMetricEntity)

    @Query("DELETE FROM body_metrics WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM body_metrics")
    suspend fun deleteAll()
}
