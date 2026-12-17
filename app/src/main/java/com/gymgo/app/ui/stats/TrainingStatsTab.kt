package com.gymgo.app.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.ui.components.DateLineChart
import com.gymgo.app.ui.components.GymGoChip
import com.gymgo.app.ui.components.GymGoSegmentedControl
import com.gymgo.app.ui.components.GymGoSelectField
import com.gymgo.app.ui.components.LineChartSeries
import com.gymgo.app.ui.components.MonthlyWorkoutHeatmap
import com.gymgo.app.ui.components.MuscleVolumeChart
import com.gymgo.app.ui.components.SearchableOptionSheet
import com.gymgo.app.ui.components.WorkoutHeatmap
import com.gymgo.app.ui.theme.GymGoTheme
import java.time.YearMonth

@Composable
fun TrainingStatsTab(viewModel: StatsViewModel) {
    val colors = GymGoTheme.colors
    val heatmapRows by viewModel.heatmapRows.collectAsStateWithLifecycle()
    val heatmapMonthRows by viewModel.heatmapMonthRows.collectAsStateWithLifecycle()
    val heatmapViewMode by viewModel.heatmapViewMode.collectAsStateWithLifecycle()
    val selectedHeatmapMonth by viewModel.selectedHeatmapMonth.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedHeatmapDate.collectAsStateWithLifecycle()
    val selectedSession by viewModel.selectedHeatmapSession.collectAsStateWithLifecycle()
    val exerciseNames by viewModel.strengthExerciseNames.collectAsStateWithLifecycle()
    val selectedExercise by viewModel.selectedExerciseName.collectAsStateWithLifecycle()
    val progressMode by viewModel.progressMode.collectAsStateWithLifecycle()
    val progressPoints by viewModel.exerciseProgressPoints.collectAsStateWithLifecycle()
    val weeklyVolume by viewModel.weeklyMuscleVolume.collectAsStateWithLifecycle()
    val volumeMode by viewModel.volumeCountMode.collectAsStateWithLifecycle()

    val effectiveExercise = selectedExercise?.takeIf { it in exerciseNames } ?: exerciseNames.firstOrNull()
    var showExerciseSheet by remember { mutableStateOf(false) }

    val visibleHeatmapRows = if (heatmapViewMode == HeatmapViewMode.MONTH) heatmapMonthRows else heatmapRows
    val activeDaysCount = remember(visibleHeatmapRows) {
        visibleHeatmapRows.count { it.strengthSets > 0 || it.cardioSets > 0 }
    }
    val totalStrengthSets = remember(visibleHeatmapRows) {
        visibleHeatmapRows.sumOf { it.strengthSets }
    }
    val currentMonth = remember { YearMonth.from(DateUtils.today()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val heatmapTrailing = if (heatmapViewMode == HeatmapViewMode.MONTH) {
                val label = if (selectedHeatmapMonth == currentMonth) "本月" else "${selectedHeatmapMonth.monthValue}月"
                "$label $activeDaysCount 天 · $totalStrengthSets 组"
            } else {
                "近一年 $activeDaysCount 天 · $totalStrengthSets 组"
            }
            StatsCard(
                title = "训练热力图",
                trailing = heatmapTrailing
            ) {
                val modes = HeatmapViewMode.entries
                GymGoSegmentedControl(
                    options = modes.map { it.label },
                    selectedIndex = modes.indexOf(heatmapViewMode).coerceAtLeast(0),
                    onSelect = { idx -> viewModel.selectHeatmapViewMode(modes[idx]) }
                )
                Spacer(Modifier.height(10.dp))
                if (heatmapViewMode == HeatmapViewMode.MONTH) {
                    MonthlyWorkoutHeatmap(
                        yearMonth = selectedHeatmapMonth,
                        rows = heatmapMonthRows,
                        selectedDate = selectedDate,
                        onSelectDate = viewModel::selectHeatmapDate,
                        onPrevMonth = { viewModel.shiftHeatmapMonth(-1) },
                        onNextMonth = { viewModel.shiftHeatmapMonth(1) },
                        canGoNext = selectedHeatmapMonth.isBefore(currentMonth)
                    )
                } else {
                    WorkoutHeatmap(
                        rows = heatmapRows,
                        selectedDate = selectedDate,
                        onSelectDate = viewModel::selectHeatmapDate
                    )
                }
                selectedDate?.let { d ->
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            val header = "${DateUtils.formatIso(d)} (${DateUtils.dayOfWeekLabel(d.dayOfWeek.value)})"
                            Text(header, style = MaterialTheme.typography.labelLarge, color = colors.accentGreen)
                            val s = selectedSession
                            if (s == null || s.exercises.none { ex -> ex.sets.any { it.completed } }) {
                                Text("当日无已完成训练记录", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                            } else {
                                Text(s.session.title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                                val strengthSets = s.exercises
                                    .filter { it.exercise.type == ExerciseType.STRENGTH.name }
                                    .sumOf { it.sets.count { st -> st.completed && !st.isWarmup } }
                                val cardioMin = s.exercises
                                    .filter { it.exercise.type == ExerciseType.CARDIO.name }
                                    .sumOf { it.sets.filter { st -> st.completed }.sumOf { st -> st.durationSec ?: 0 } } / 60
                                Text(
                                    text = "力量有效组：$strengthSets 组" + if (cardioMin > 0) " · 有氧：$cardioMin 分钟" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            StatsCard(title = "动作进步曲线") {
                if (exerciseNames.isEmpty()) {
                    Text(
                        text = "完成至少一次力量训练后，即可在此查看最高重量、估算 1RM（Epley）和单次容量趋势。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                } else {
                    GymGoSelectField(
                        value = effectiveExercise,
                        placeholder = "选择动作",
                        onClick = { showExerciseSheet = true }
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProgressMetricMode.entries.forEach { mode ->
                            GymGoChip(
                                text = mode.label,
                                selected = progressMode == mode,
                                onClick = { viewModel.selectProgressMode(mode) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    progressPoints.lastOrNull()?.let { (_, latestVal) ->
                        val maxVal = progressPoints.maxOf { it.second }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "最近：${DateUtils.formatNumber(latestVal)} ${progressMode.unit}",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accentGreen,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "峰值：${DateUtils.formatNumber(maxVal)} ${progressMode.unit}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accentBlue,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    DateLineChart(
                        series = listOf(
                            LineChartSeries(
                                label = progressMode.label,
                                color = colors.accentGreen,
                                points = progressPoints
                            )
                        ),
                        unit = progressMode.unit
                    )
                }
            }
        }

        item {
            StatsCard(
                title = "本周肌群训练量",
                trailing = "实际 vs 计划"
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VolumeCountMode.entries.forEach { mode ->
                        GymGoChip(
                            text = mode.label,
                            selected = volumeMode == mode,
                            onClick = { viewModel.selectVolumeCountMode(mode) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                MuscleVolumeChart(items = weeklyVolume)
            }
        }
    }

    if (showExerciseSheet) {
        SearchableOptionSheet(
            title = "选择力量动作",
            options = exerciseNames,
            selectedOption = effectiveExercise,
            onSelect = viewModel::selectExercise,
            onDismiss = { showExerciseSheet = false },
            searchPlaceholder = "搜索动作名称..."
        )
    }
}

@Composable
internal fun StatsCard(
    title: String,
    trailing: String? = null,
    content: @Composable () -> Unit
) {
    val colors = GymGoTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                trailing?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
