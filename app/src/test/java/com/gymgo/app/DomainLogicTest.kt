package com.gymgo.app

import com.gymgo.app.data.db.BodyMetricEntity
import com.gymgo.app.data.model.AppJson
import com.gymgo.app.data.model.BodySide
import com.gymgo.app.data.model.MetricCondition
import com.gymgo.app.data.model.MetricType
import com.gymgo.app.data.model.PlanCycleJson
import com.gymgo.app.data.model.PlanStatus
import com.gymgo.app.data.model.SleepQuality
import com.gymgo.app.data.prefs.SetCheckMode
import com.gymgo.app.data.repo.ExportBackupRepository
import com.gymgo.app.data.repo.WebDavRepository
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.domain.ExerciseLibrary
import com.gymgo.app.domain.MuscleGroup
import com.gymgo.app.domain.SamplePlanProvider
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DomainLogicTest {

    @Test
    fun planStatusComputedStrictlyFromDates() {
        val today = LocalDate.of(2026, 5, 10)
        assertEquals(PlanStatus.UPCOMING, DateUtils.computePlanStatus("2026-05-11", "2026-06-07", today))
        assertEquals(PlanStatus.ACTIVE, DateUtils.computePlanStatus("2026-05-01", "2026-05-10", today))
        assertEquals(PlanStatus.ACTIVE, DateUtils.computePlanStatus("2026-05-10", "2026-05-31", today))
        assertEquals(PlanStatus.ENDED, DateUtils.computePlanStatus("2026-04-01", "2026-05-09", today))
    }

    @Test
    fun dateOverlapDetectsBoundaryAndDisjoint() {
        assertTrue(DateUtils.datesOverlap("2026-01-01", "2026-01-28", "2026-01-28", "2026-02-24"))
        assertTrue(DateUtils.datesOverlap("2026-01-10", "2026-01-20", "2026-01-01", "2026-01-31"))
        assertFalse(DateUtils.datesOverlap("2026-01-01", "2026-01-28", "2026-01-29", "2026-02-25"))
    }

    @Test
    fun shiftCycleForwardPreservesExactLengthContiguously() {
        val (newStart, newEnd) = DateUtils.shiftCycleForward("2026-01-01", "2026-01-28")
        assertEquals("2026-01-29", newStart)
        assertEquals("2026-02-25", newEnd)
    }

    @Test
    fun epley1RmFormula() {
        assertEquals(100.0, DateUtils.estimateEpley1Rm(100.0, 1), 0.001)
        assertEquals(120.0, DateUtils.estimateEpley1Rm(100.0, 6), 0.001)
        assertEquals(133.333, DateUtils.estimateEpley1Rm(100.0, 10), 0.01)
    }

    @Test
    fun sevenDayMovingAverageSkipsMissingDatesWithoutZeroFill() {
        val pts = listOf(
            LocalDate.of(2026, 5, 1) to 70.0,
            LocalDate.of(2026, 5, 3) to 72.0,
            LocalDate.of(2026, 5, 15) to 74.0
        )
        val ma = DateUtils.compute7DayMovingAverage(pts)
        assertEquals(3, ma.size)
        assertEquals(70.0, ma[0].second, 0.001)
        assertEquals(71.0, ma[1].second, 0.001)
        // May 15 has no prior point within [May 9, May 15], so average is strictly 74.0 (never zero-filled)
        assertEquals(74.0, ma[2].second, 0.001)
    }

    @Test
    fun starterPlanJsonRoundTrip() {
        val plan = SamplePlanProvider.createStarterPlan(LocalDate.of(2026, 5, 11))
        val json = AppJson.encodeToString(plan)
        val decoded = AppJson.decodeFromString<PlanCycleJson>(json)
        assertEquals(plan.title, decoded.title)
        assertEquals(7, decoded.days.size)
        assertTrue(decoded.days.first { it.dayOfWeek == 1 }.exercises.isNotEmpty())
        assertTrue(decoded.days.first { it.dayOfWeek == 3 }.isRestDay)
    }

    @Test
    fun parseDefaultRepsHandlesRanges() {
        assertEquals(8, DateUtils.parseDefaultReps("8-12"))
        assertEquals(15, DateUtils.parseDefaultReps("15/侧"))
        assertEquals(null, DateUtils.parseDefaultReps("AMRAP"))
    }

    @Test
    fun muscleGroupNormalizationAndLibraryCoverage() {
        assertTrue(ExerciseLibrary.all.size >= 90)
        assertEquals(MuscleGroup.CHEST, MuscleGroup.normalizePrimary("上胸"))
        assertEquals(MuscleGroup.CHEST, MuscleGroup.normalizePrimary("整体胸肌"))
        assertEquals(MuscleGroup.QUADS, MuscleGroup.normalizePrimary("股四头肌、臀部"))
        assertEquals(MuscleGroup.CALVES, MuscleGroup.normalizePrimary("腓肠肌、比目鱼肌"))
        assertEquals(MuscleGroup.BICEPS, MuscleGroup.normalizePrimary("肱肌、肱桡肌、二头"))
        assertEquals(MuscleGroup.UPPER_BACK, MuscleGroup.normalizePrimary("中上背、斜方肌"))

        val (primary, secondary) = ExerciseLibrary.resolveMuscles("平板杠铃卧推", "整体胸肌")
        assertEquals(MuscleGroup.CHEST, primary)
        assertTrue(MuscleGroup.TRICEPS in secondary)
        assertTrue(MuscleGroup.FRONT_DELT in secondary)

        val searchHits = ExerciseLibrary.search("侧平举")
        assertTrue(searchHits.size >= 3)
        assertTrue(ExerciseLibrary.all.size >= 130)
        // Order-independent & fuzzy search checks
        assertTrue(ExerciseLibrary.search("哑铃 上斜").any { it.name.contains("上斜哑铃") })
        assertTrue(ExerciseLibrary.search("哑铃上斜").any { it.name.contains("上斜哑铃") })
        assertTrue(ExerciseLibrary.search("绳索侧").any { it.name.contains("侧平举") })
    }

    @Test
    fun restSecondsResolvesWithThreeTierPriority() {
        assertEquals(180, DateUtils.resolveRestSeconds(180, 120, 90))
        assertEquals(120, DateUtils.resolveRestSeconds(null, 120, 90))
        assertEquals(120, DateUtils.resolveRestSeconds(0, 120, 90))
        assertEquals(90, DateUtils.resolveRestSeconds(null, 0, 90))
        assertEquals(90, DateUtils.resolveRestSeconds(null, null, 90))
        assertEquals(listOf(180, 150, 120), DateUtils.parseSetRestSecondsInput("180, 150，120"))
        assertEquals(null, DateUtils.parseSetRestSecondsInput("   "))
    }

    @Test
    fun webDavResolveDirUrlAppendsDefaultWithoutDuplicating() {
        assertEquals(
            "https://dav.jianguoyun.com/dav/GymGo/",
            WebDavRepository.resolveDirUrl("https://dav.jianguoyun.com/dav/", "GymGo")
        )
        assertEquals(
            "https://dav.jianguoyun.com/dav/GymGo/",
            WebDavRepository.resolveDirUrl("https://dav.jianguoyun.com/dav", "GymGo")
        )
        assertEquals(
            "https://dav.jianguoyun.com/dav/GymGo/",
            WebDavRepository.resolveDirUrl("https://dav.jianguoyun.com/dav/GymGo/", "GymGo")
        )
        assertEquals(
            "https://dav.jianguoyun.com/dav/gymgo/",
            WebDavRepository.resolveDirUrl("https://dav.jianguoyun.com/dav/gymgo", "GymGo")
        )
        assertEquals(
            "https://dav.jianguoyun.com/dav/backups/GymGo/",
            WebDavRepository.resolveDirUrl("https://dav.jianguoyun.com/dav/", "/backups/GymGo/")
        )
        assertEquals(
            "https://dav.jianguoyun.com/dav/",
            WebDavRepository.resolveDirUrl("https://dav.jianguoyun.com/dav/", "  ")
        )
        assertEquals(SetCheckMode.QUICK_CHECK, SetCheckMode.fromString(null))
        assertEquals(SetCheckMode.CONFIRM_DIALOG, SetCheckMode.fromString("CONFIRM_DIALOG"))
    }

    @Test
    fun aiBodySummaryShowsBaselineChangesAndChronologicalProgression() {
        val zone = ZoneId.of("Asia/Shanghai")
        fun ts(iso: String): Long = DateUtils.localDateStartMillis(LocalDate.parse(iso), zone) + 3600_000L

        val metrics = listOf(
            // Weight: 3 points inside range [12-19..12-25]
            BodyMetricEntity(timestamp = ts("2026-12-19"), metricType = MetricType.WEIGHT.name, condition = MetricCondition.FASTED.name, value = 70.6),
            BodyMetricEntity(timestamp = ts("2026-12-22"), metricType = MetricType.WEIGHT.name, condition = MetricCondition.FASTED.name, value = 70.2),
            BodyMetricEntity(timestamp = ts("2026-12-25"), metricType = MetricType.WEIGHT.name, condition = MetricCondition.FASTED.name, value = 69.8),
            // Waist: 1 pre-range baseline + 1 in-range record -> should compare against pre-range baseline
            BodyMetricEntity(timestamp = ts("2026-12-10"), metricType = MetricType.WAIST.name, condition = MetricCondition.FASTED.name, value = 80.0),
            BodyMetricEntity(timestamp = ts("2026-12-22"), metricType = MetricType.WAIST.name, condition = MetricCondition.FASTED.name, value = 79.2),
            // Chest: only 1 record ever inside range -> marked as first record without baseline
            BodyMetricEntity(timestamp = ts("2026-12-21"), metricType = MetricType.CHEST.name, condition = MetricCondition.RELAXED.name, value = 98.0),
            // Arm: unchanged vs pre-range baseline -> explicitly reports 持平 rather than single raw number
            BodyMetricEntity(timestamp = ts("2026-12-08"), metricType = MetricType.ARM.name, side = BodySide.LEFT.name, condition = MetricCondition.RELAXED.name, value = 36.0),
            BodyMetricEntity(timestamp = ts("2026-12-23"), metricType = MetricType.ARM.name, side = BodySide.LEFT.name, condition = MetricCondition.RELAXED.name, value = 36.0),
            // Thigh: only pre-range records -> separated into pre-range reference
            BodyMetricEntity(timestamp = ts("2026-11-20"), metricType = MetricType.THIGH.name, side = BodySide.LEFT.name, condition = MetricCondition.RELAXED.name, value = 55.5),
            BodyMetricEntity(timestamp = ts("2026-12-05"), metricType = MetricType.THIGH.name, side = BodySide.LEFT.name, condition = MetricCondition.RELAXED.name, value = 56.0),
            // Sleep: previous period + current period
            BodyMetricEntity(timestamp = ts("2026-12-14"), metricType = MetricType.SLEEP.name, value = 7.0, quality = SleepQuality.FAIR.name),
            BodyMetricEntity(timestamp = ts("2026-12-20"), metricType = MetricType.SLEEP.name, value = 7.5, quality = SleepQuality.GOOD.name),
            BodyMetricEntity(timestamp = ts("2026-12-24"), metricType = MetricType.SLEEP.name, value = 8.0, quality = SleepQuality.GOOD.name)
        )

        val summary = ExportBackupRepository.buildAiBodySummary(
            allMetrics = metrics,
            startDate = LocalDate.of(2026, 12, 19),
            endDate = LocalDate.of(2026, 12, 25),
            zoneId = zone
        )

        // Weight 7-day MA series
        assertEquals(3, summary.weight7DayAvgSeries.size)
        assertEquals(70.6, summary.weight7DayAvgStart!!, 0.01)
        assertEquals(70.2, summary.weight7DayAvgEnd!!, 0.01)
        assertEquals(-0.4, summary.weight7DayAvgDelta!!, 0.01)

        // Sleep summary with previous period comparison
        val sleep = summary.sleepSummary
        assertNotNull(sleep)
        assertEquals(7.75, sleep!!.avgHours, 0.01)
        assertEquals(7.0, sleep.prevPeriodAvgHours!!, 0.01)
        assertEquals(0.75, sleep.deltaHours!!, 0.01)
        assertEquals(2, sleep.records.size)

        // Waist compares against pre-range baseline
        val waist = summary.measurements.first { it.metric == MetricType.WAIST.label }
        assertTrue(waist.hasInRangeData)
        assertTrue(waist.baselineFromPreRange)
        assertEquals("2026-12-10", waist.startDate)
        assertEquals("2026-12-22", waist.endDate)
        assertEquals(-0.8, waist.delta, 0.01)

        // Thigh is marked as pre-range only
        val thigh = summary.measurements.first { it.metric == MetricType.THIGH.label }
        assertFalse(thigh.hasInRangeData)
        assertEquals(0.5, thigh.delta, 0.01)

        val md = ExportBackupRepository.formatBodySummaryMarkdown(summary, "2026-12-25")
        assertTrue(md.contains("均重变化：12-19 70.6 → 12-22 70.4 (-0.2) → 12-25 70.2 (-0.2)"))
        assertTrue(md.contains("变化过程：12-19 70.6 → 12-22 70.2 (-0.4) → 12-25 69.8 (-0.4)"))
        assertTrue(md.contains("对比期前基准 2026-12-10 → 2026-12-22"))
        assertTrue(md.contains("持平 0cm"))
        assertTrue(md.contains("首次记录，暂无更早基准可对比"))
        assertTrue(md.contains("区间内未复测（期前最近参考）"))
        assertTrue(md.contains("较上一周期 7h，+45m"))
        assertTrue(md.contains("逐日记录：12-20 7h 30m(好) → 12-24 8h(好)"))
    }
}
