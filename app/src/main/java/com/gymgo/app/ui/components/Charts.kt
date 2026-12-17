package com.gymgo.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymgo.app.data.db.DailyHeatmapRow
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.ui.theme.GymGoColors
import com.gymgo.app.ui.theme.GymGoTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.floor

private fun heatmapCellColor(
    data: DailyHeatmapRow?,
    isFuture: Boolean,
    colors: GymGoColors
): Color = when {
    isFuture -> Color.Transparent
    data == null || (data.strengthSets == 0 && data.cardioSets == 0) -> colors.surfaceHighest
    data.strengthSets == 0 && data.cardioSets > 0 -> colors.accentBlue.copy(alpha = 0.78f)
    data.strengthSets < 6 -> colors.accentGreen.copy(alpha = 0.35f)
    data.strengthSets < 12 -> colors.accentGreen.copy(alpha = 0.62f)
    data.strengthSets < 18 -> colors.accentGreen.copy(alpha = 0.85f)
    else -> colors.accentGreen
}

@Composable
private fun HeatmapLegend() {
    val colors = GymGoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("少", fontSize = 10.sp, color = colors.textMuted)
        Spacer(Modifier.width(4.dp))
        listOf(
            colors.surfaceHighest,
            colors.accentGreen.copy(alpha = 0.35f),
            colors.accentGreen.copy(alpha = 0.65f),
            colors.accentGreen,
            colors.accentBlue.copy(alpha = 0.78f)
        ).forEach { c ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c)
            )
            Spacer(Modifier.width(3.dp))
        }
        Text("多 / 纯有氧(蓝)", fontSize = 10.sp, color = colors.textMuted)
    }
}

@Composable
fun MonthlyWorkoutHeatmap(
    yearMonth: YearMonth,
    rows: List<DailyHeatmapRow>,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    canGoNext: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = GymGoTheme.colors
    val today = remember { DateUtils.today() }
    val rowMap = remember(rows) { rows.associateBy { it.date } }
    val firstDay = remember(yearMonth) { yearMonth.atDay(1) }
    val daysInMonth = remember(yearMonth) { yearMonth.lengthOfMonth() }
    val leadingBlanks = remember(firstDay) { firstDay.dayOfWeek.value - 1 }
    val totalRows = remember(leadingBlanks, daysInMonth) { (leadingBlanks + daysInMonth + 6) / 7 }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "上个月",
                    tint = colors.textSecondary
                )
            }
            Text(
                text = "${yearMonth.year}年${yearMonth.monthValue}月",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            IconButton(onClick = onNextMonth, enabled = canGoNext, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "下个月",
                    tint = if (canGoNext) colors.textSecondary else colors.textMuted.copy(alpha = 0.35f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (r in 0 until totalRows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    for (c in 0..6) {
                        val dayNum = r * 7 + c - leadingBlanks + 1
                        if (dayNum !in 1..daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).height(38.dp))
                        } else {
                            val date = yearMonth.atDay(dayNum)
                            val isFuture = date.isAfter(today)
                            val isToday = date == today
                            val isSelected = selectedDate == date
                            val data = rowMap[DateUtils.formatIso(date)]
                            val hasWork = data != null && (data.strengthSets > 0 || data.cardioSets > 0)
                            val isHighIntensity = data != null && (data.strengthSets >= 12 || (data.strengthSets == 0 && data.cardioSets > 0))
                            val bg = when {
                                isSelected -> colors.textPrimary
                                else -> heatmapCellColor(data, isFuture, colors)
                            }
                            val fg = when {
                                isSelected -> colors.bg
                                isFuture -> colors.textMuted.copy(alpha = 0.4f)
                                isHighIntensity -> colors.onAccentGreen
                                hasWork -> colors.textPrimary
                                isToday -> colors.accentGreen
                                else -> colors.textSecondary
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .then(
                                        if (isToday && !isSelected) {
                                            Modifier.border(1.5.dp, colors.accentGreen, RoundedCornerShape(8.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable(enabled = !isFuture) { onSelectDate(date) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dayNum.toString(),
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = if (isToday || isSelected || hasWork) FontWeight.SemiBold else FontWeight.Normal,
                                    color = fg
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HeatmapLegend()
    }
}

@Composable
fun WorkoutHeatmap(
    rows: List<DailyHeatmapRow>,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    weeksToShow: Int = 52
) {
    val colors = GymGoTheme.colors
    val today = remember { DateUtils.today() }
    val endSunday = remember(today) { today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)) }
    val startMonday = remember(endSunday, weeksToShow) {
        endSunday.minusWeeks((weeksToShow - 1).toLong()).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val rowMap = remember(rows) { rows.associateBy { it.date } }
    val scrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    val cellSize = 13.dp
    val cellGap = 3.dp

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(top = 18.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(cellGap)
            ) {
                listOf("一", "", "三", "", "五", "", "日").forEach { label ->
                    Box(
                        modifier = Modifier.height(cellSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 9.sp, color = colors.textMuted)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(cellGap)
            ) {
                for (w in 0 until weeksToShow) {
                    val weekMonday = startMonday.plusWeeks(w.toLong())
                    val prevWeekMonday = weekMonday.minusWeeks(1)
                    val showMonth = w == 0 || weekMonday.month != prevWeekMonday.month

                    Column(verticalArrangement = Arrangement.spacedBy(cellGap)) {
                        Box(
                            modifier = Modifier
                                .height(15.dp)
                                .width(cellSize),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (showMonth) {
                                Text(
                                    text = "${weekMonday.monthValue}月",
                                    fontSize = 9.sp,
                                    color = colors.textMuted,
                                    softWrap = false,
                                    maxLines = 1,
                                    overflow = TextOverflow.Visible
                                )
                            }
                        }
                        for (d in 0..6) {
                            val date = weekMonday.plusDays(d.toLong())
                            val isFuture = date.isAfter(today)
                            val iso = DateUtils.formatIso(date)
                            val data = rowMap[iso]
                            val color = heatmapCellColor(data, isFuture, colors)
                            val isSelected = selectedDate == date
                            Box(
                                modifier = Modifier
                                    .size(cellSize)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (isSelected) colors.textPrimary else color)
                                    .clickable(enabled = !isFuture) { onSelectDate(date) }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        HeatmapLegend()
    }
}

data class LineChartSeries(
    val label: String,
    val color: Color,
    val points: List<Pair<LocalDate, Double>>,
    val dashed: Boolean = false,
    val showDots: Boolean = true
)

@Composable
fun DateLineChart(
    series: List<LineChartSeries>,
    unit: String,
    modifier: Modifier = Modifier,
    emptyText: String = "暂无足够数据"
) {
    val colors = GymGoTheme.colors
    val allPoints = remember(series) { series.flatMap { it.points } }
    if (allPoints.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(160.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        }
        return
    }

    val minDate = remember(allPoints) { allPoints.minOf { it.first } }
    val maxDate = remember(allPoints) { allPoints.maxOf { it.first } }
    val totalDays = remember(minDate, maxDate) {
        ChronoUnit.DAYS.between(minDate, maxDate).coerceAtLeast(1L).toFloat()
    }
    val rawMin = remember(allPoints) { allPoints.minOf { it.second } }
    val rawMax = remember(allPoints) { allPoints.maxOf { it.second } }
    val padding = ((rawMax - rawMin) * 0.15).coerceAtLeast(if (rawMax == rawMin) 1.0 else 0.2)
    val yMin = floor((rawMin - padding) * 10.0) / 10.0
    val yMax = ceil((rawMax + padding) * 10.0) / 10.0
    val ySpan = (yMax - yMin).coerceAtLeast(0.5)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .width(42.dp)
                    .height(175.dp)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                val mid = (yMax + yMin) / 2.0
                Text(DateUtils.formatNumber(yMax), fontSize = 10.sp, color = colors.textMuted, fontFamily = FontFamily.Monospace)
                Text(DateUtils.formatNumber(mid), fontSize = 10.sp, color = colors.textMuted, fontFamily = FontFamily.Monospace)
                Text(DateUtils.formatNumber(yMin), fontSize = 10.sp, color = colors.textMuted, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.width(8.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(175.dp)
                    .padding(vertical = 10.dp, horizontal = 6.dp)
            ) {
                val w = size.width
                val h = size.height

                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = h * frac
                    drawLine(
                        color = colors.outlineSubtle,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                series.forEach { s ->
                    if (s.points.isEmpty()) return@forEach
                    val sorted = s.points.sortedBy { it.first }
                    val coords = sorted.map { (d, v) ->
                        val x = if (minDate == maxDate) {
                            w / 2f
                        } else {
                            (ChronoUnit.DAYS.between(minDate, d) / totalDays) * w
                        }
                        val y = h - (((v - yMin) / ySpan).toFloat().coerceIn(0f, 1f) * h)
                        Offset(x, y)
                    }

                    if (coords.size >= 2) {
                        val path = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                lineTo(coords[i].x, coords[i].y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = s.color,
                            style = Stroke(
                                width = if (s.dashed) 2.dp.toPx() else 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null
                            )
                        )
                    }

                    if (s.showDots) {
                        coords.forEach { pt ->
                            drawCircle(color = s.color, radius = 3.5.dp.toPx(), center = pt)
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 50.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(DateUtils.formatShortMd(minDate), fontSize = 10.sp, color = colors.textMuted)
            if (minDate != maxDate) {
                Text(DateUtils.formatShortMd(maxDate), fontSize = 10.sp, color = colors.textMuted)
            }
        }
        if (series.size > 1) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End)
            ) {
                series.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(width = 12.dp, height = 3.dp)
                                .background(s.color, RoundedCornerShape(2.dp))
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("${s.label} ($unit)", fontSize = 11.sp, color = colors.textSecondary)
                    }
                }
            }
        }
    }
}

data class MuscleVolumeItem(
    val muscle: String,
    val actualSets: Double,
    val targetSets: Double
)

@Composable
fun MuscleVolumeChart(
    items: List<MuscleVolumeItem>,
    modifier: Modifier = Modifier
) {
    val colors = GymGoTheme.colors
    if (items.isEmpty()) {
        Text("本周暂无训练量数据", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        return
    }
    val maxSets = remember(items) {
        items.maxOf { maxOf(it.actualSets, it.targetSets) }.coerceAtLeast(1.0)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { item ->
            val reachedTarget = item.targetSets > 0.0 && item.actualSets >= item.targetSets
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(item.muscle, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                    val targetLabel = if (item.targetSets > 0.0) " / 目标 ${DateUtils.formatNumber(item.targetSets)} 组" else ""
                    Text(
                        text = "${DateUtils.formatNumber(item.actualSets)} 组$targetLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (reachedTarget) colors.accentGreen else colors.textSecondary,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.surfaceHighest)
                ) {
                    if (item.targetSets > 0.0) {
                        val targetFrac = (item.targetSets / maxSets).toFloat().coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(targetFrac)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(colors.outlineStrong.copy(alpha = 0.55f))
                        )
                    }
                    val actualFrac = (item.actualSets / maxSets).toFloat().coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(actualFrac)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (reachedTarget) colors.accentGreen else colors.accentBlue)
                    )
                }
            }
        }
    }
}
