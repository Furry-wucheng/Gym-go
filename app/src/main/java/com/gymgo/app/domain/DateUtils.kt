package com.gymgo.app.domain

import com.gymgo.app.data.model.PlanStatus
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

object DateUtils {
    private val isoFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val mdFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
    private val shortMdFormatter = DateTimeFormatter.ofPattern("MM-dd", Locale.US)

    fun today(): LocalDate = LocalDate.now()

    fun todayIso(): String = today().format(isoFormatter)

    fun formatIso(date: LocalDate): String = date.format(isoFormatter)

    fun parseIso(raw: String): LocalDate? = runCatching { LocalDate.parse(raw.trim(), isoFormatter) }.getOrNull()

    fun formatMonthDay(date: LocalDate): String = date.format(mdFormatter)

    fun formatShortMd(date: LocalDate): String = date.format(shortMdFormatter)

    fun millisToLocalDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    fun localDateStartMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    fun localDateEndMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L

    fun dayOfWeekLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周?"
    }

    fun dayOfWeekShort(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        6 -> "六"
        7 -> "日"
        else -> "?"
    }

    fun weekDatesContaining(date: LocalDate): List<LocalDate> {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0L..6L).map { monday.plusDays(it) }
    }

    fun computePlanStatus(startDate: String, endDate: String, today: LocalDate = today()): PlanStatus {
        val start = parseIso(startDate) ?: return PlanStatus.ENDED
        val end = parseIso(endDate) ?: return PlanStatus.ENDED
        return when {
            today.isBefore(start) -> PlanStatus.UPCOMING
            today.isAfter(end) -> PlanStatus.ENDED
            else -> PlanStatus.ACTIVE
        }
    }

    fun datesOverlap(startA: String, endA: String, startB: String, endB: String): Boolean {
        val sA = parseIso(startA) ?: return false
        val eA = parseIso(endA) ?: return false
        val sB = parseIso(startB) ?: return false
        val eB = parseIso(endB) ?: return false
        return !eA.isBefore(sB) && !eB.isBefore(sA)
    }

    /**
     * Shifts a cycle's [startDate, endDate] forward by an equal-length contiguous period.
     * Example: 2026-01-01..2026-01-28 (28 days) -> 2026-01-29..2026-02-25 (28 days).
     */
    fun shiftCycleForward(startDate: String, endDate: String): Pair<String, String> {
        val start = parseIso(startDate) ?: today()
        val end = parseIso(endDate) ?: start.plusDays(27)
        val lengthDays = ChronoUnit.DAYS.between(start, end).coerceAtLeast(0L)
        val newStart = end.plusDays(1)
        val newEnd = newStart.plusDays(lengthDays)
        return formatIso(newStart) to formatIso(newEnd)
    }

    fun daysBetween(from: LocalDate, to: LocalDate): Long = ChronoUnit.DAYS.between(from, to)

    fun relativeDaysLabel(date: LocalDate, today: LocalDate = today()): String {
        val diff = ChronoUnit.DAYS.between(date, today)
        return when {
            diff == 0L -> "今天"
            diff == 1L -> "昨天"
            diff == 2L -> "前天"
            diff > 0L -> "${diff}天前"
            diff == -1L -> "明天"
            else -> "${-diff}天后"
        }
    }

    fun formatDurationMmSs(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun formatDurationReadable(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return when {
            m > 0 && s > 0 -> "${m}分${s}秒"
            m > 0 -> "${m}分钟"
            else -> "${s}秒"
        }
    }

    fun formatSleepHours(hours: Double): String {
        val totalMinutes = (hours * 60.0).roundToInt().coerceAtLeast(0)
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return if (m == 0) "${h}h" else "${h}h ${m}m"
    }

    fun formatWeight(weight: Double): String {
        return if (weight % 1.0 == 0.0) {
            weight.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", weight)
        }
    }

    fun formatNumber(value: Double, decimals: Int = 1): String {
        return if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(Locale.US, "%.${decimals}f", value)
        }
    }

    /**
     * Epley 1RM estimation formula: w * (1 + r / 30). For r <= 1, returns w.
     */
    fun estimateEpley1Rm(weightKg: Double, reps: Int): Double {
        if (reps <= 1) return weightKg
        return weightKg * (1.0 + reps / 30.0)
    }

    /**
     * Computes trailing 7-day moving average (inclusive calendar window [date-6, date])
     * for chronologically sorted (LocalDate, Double) points.
     */
    fun compute7DayMovingAverage(points: List<Pair<LocalDate, Double>>): List<Pair<LocalDate, Double>> {
        if (points.isEmpty()) return emptyList()
        val sorted = points.sortedBy { it.first }
        return sorted.mapIndexed { idx, (date, _) ->
            val windowStart = date.minusDays(6)
            var sum = 0.0
            var count = 0
            for (j in idx downTo 0) {
                val (d, v) = sorted[j]
                if (d.isBefore(windowStart)) break
                sum += v
                count++
            }
            date to (sum / count)
        }
    }

    /**
     * Parses the first integer from a repRange string such as "8-12", "10", or "12/侧".
     */
    fun parseDefaultReps(repRange: String): Int? {
        val match = Regex("\\d+").find(repRange) ?: return null
        return match.value.toIntOrNull()
    }

    /**
     * Resolves rest duration in seconds with strict 3-tier priority:
     *   1) Per-set override (if > 0)
     *   2) Plan/exercise rest (if > 0)
     *   3) Settings default fallback (clamped >= 15s)
     */
    fun resolveRestSeconds(
        setRestSeconds: Int?,
        exerciseRestSeconds: Int?,
        defaultRestSeconds: Int
    ): Int {
        return setRestSeconds?.takeIf { it > 0 }
            ?: exerciseRestSeconds?.takeIf { it > 0 }
            ?: defaultRestSeconds.coerceAtLeast(15)
    }

    /**
     * Parses a comma-separated list of per-set rest seconds (e.g. "180, 150, 120").
     */
    fun parseSetRestSecondsInput(raw: String): List<Int>? {
        val parsed = raw.split(",", "，", " ")
            .mapNotNull { it.trim().toIntOrNull()?.takeIf { s -> s > 0 }?.coerceIn(15, 600) }
        return parsed.takeIf { it.isNotEmpty() }
    }
}
