package com.gymgo.app

import com.gymgo.app.data.model.AppJson
import com.gymgo.app.data.model.PlanCycleJson
import com.gymgo.app.data.model.PlanStatus
import com.gymgo.app.data.prefs.SetCheckMode
import com.gymgo.app.data.repo.WebDavRepository
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.domain.ExerciseLibrary
import com.gymgo.app.domain.MuscleGroup
import com.gymgo.app.domain.SamplePlanProvider
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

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
}
