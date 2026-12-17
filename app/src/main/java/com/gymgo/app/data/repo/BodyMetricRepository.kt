package com.gymgo.app.data.repo

import com.gymgo.app.data.db.BodyMetricDao
import com.gymgo.app.data.db.BodyMetricEntity
import com.gymgo.app.data.db.GymGoDatabase
import com.gymgo.app.data.model.BodySide
import com.gymgo.app.data.model.MetricCondition
import com.gymgo.app.data.model.MetricType
import com.gymgo.app.data.model.SleepQuality
import kotlinx.coroutines.flow.Flow

class BodyMetricRepository(
    private val dbProvider: () -> GymGoDatabase
) {
    private val dao: BodyMetricDao get() = dbProvider().bodyMetricDao()

    fun observeAll(): Flow<List<BodyMetricEntity>> = dao.observeAllMetrics()

    fun observeByTypeAndCondition(
        type: MetricType,
        condition: MetricCondition
    ): Flow<List<BodyMetricEntity>> = dao.observeByTypeAndCondition(type.name, condition.name)

    suspend fun getInRange(startMillis: Long, endMillis: Long): List<BodyMetricEntity> =
        dao.getMetricsInRange(startMillis, endMillis)

    suspend fun logSingle(
        type: MetricType,
        value: Double,
        condition: MetricCondition = type.defaultCondition,
        side: BodySide = BodySide.NONE,
        quality: SleepQuality? = null,
        note: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) {
        dao.insert(
            BodyMetricEntity(
                timestamp = timestamp,
                metricType = type.name,
                side = side.name,
                condition = condition.name,
                value = value,
                quality = quality?.name,
                note = note.trim()
            )
        )
    }

    suspend fun logBilateral(
        type: MetricType,
        leftValue: Double?,
        rightValue: Double?,
        condition: MetricCondition,
        note: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) {
        val entries = mutableListOf<BodyMetricEntity>()
        if (leftValue != null) {
            entries += BodyMetricEntity(
                timestamp = timestamp,
                metricType = type.name,
                side = BodySide.LEFT.name,
                condition = condition.name,
                value = leftValue,
                note = note.trim()
            )
        }
        if (rightValue != null) {
            entries += BodyMetricEntity(
                timestamp = timestamp,
                metricType = type.name,
                side = BodySide.RIGHT.name,
                condition = condition.name,
                value = rightValue,
                note = note.trim()
            )
        }
        if (entries.isNotEmpty()) {
            dao.insertAll(entries)
        }
    }

    suspend fun insertBatch(entries: List<BodyMetricEntity>) {
        if (entries.isNotEmpty()) {
            dao.insertAll(entries)
        }
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }
}
