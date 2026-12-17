package com.gymgo.app.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymgo.app.data.db.BodyMetricEntity
import com.gymgo.app.data.model.BodySide
import com.gymgo.app.data.model.MetricCondition
import com.gymgo.app.data.model.MetricType
import com.gymgo.app.data.model.SleepQuality
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.ui.components.DateLineChart
import com.gymgo.app.ui.components.GymGoChip
import com.gymgo.app.ui.components.LineChartSeries
import com.gymgo.app.ui.theme.GymGoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodySleepTab(viewModel: StatsViewModel) {
    val colors = GymGoTheme.colors
    val allMetrics by viewModel.allBodyMetrics.collectAsStateWithLifecycle()
    val chartType by viewModel.selectedMetricType.collectAsStateWithLifecycle()
    val chartCondition by viewModel.selectedCondition.collectAsStateWithLifecycle()

    var quickLogType by remember { mutableStateOf<MetricType?>(null) }
    var showBatchSheet by remember { mutableStateOf(false) }

    val latestByType = remember(allMetrics) {
        allMetrics.groupBy { it.metricType }.mapValues { (_, list) -> list.maxByOrNull { it.timestamp } }
    }

    // Build trend chart series strictly isolated by (metricType, condition)
    val chartSeries = remember(allMetrics, chartType, chartCondition, colors) {
        val filtered = allMetrics
            .filter { it.metricType == chartType.name && it.condition == chartCondition.name }
            .sortedBy { it.timestamp }

        if (chartType.isBilateral) {
            val leftPts = filtered.filter { it.side == BodySide.LEFT.name }
                .groupBy { DateUtils.millisToLocalDate(it.timestamp) }
                .map { (d, l) -> d to l.last().value }
                .sortedBy { it.first }
            val rightPts = filtered.filter { it.side == BodySide.RIGHT.name }
                .groupBy { DateUtils.millisToLocalDate(it.timestamp) }
                .map { (d, l) -> d to l.last().value }
                .sortedBy { it.first }
            buildList {
                if (leftPts.isNotEmpty()) add(LineChartSeries("左", colors.accentGreen, leftPts))
                if (rightPts.isNotEmpty()) add(LineChartSeries("右", colors.accentBlue, rightPts))
            }
        } else {
            val pts = filtered
                .groupBy { DateUtils.millisToLocalDate(it.timestamp) }
                .map { (d, l) -> d to l.last().value }
                .sortedBy { it.first }
            val mainColor = if (chartType == MetricType.SLEEP) colors.accentPurple else colors.accentGreen
            buildList {
                if (pts.isNotEmpty()) {
                    add(LineChartSeries(chartType.label, mainColor, pts))
                }
                if (chartType == MetricType.WEIGHT && pts.size >= 2) {
                    val ma = DateUtils.compute7DayMovingAverage(pts)
                    add(LineChartSeries("7日均线", colors.accentAmber, ma, dashed = true, showDots = false))
                }
            }
        }
    }

    val recentForSelected = remember(allMetrics, chartType, chartCondition) {
        allMetrics
            .filter { it.metricType == chartType.name && it.condition == chartCondition.name }
            .sortedByDescending { it.timestamp }
            .take(15)
    }

    val metricPairs = remember { MetricType.entries.chunked(2) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header row with batch entry
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("点卡片切趋势图，点 + 速录", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                TextButton(onClick = { showBatchSheet = true }) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.accentBlue)
                    Spacer(Modifier.width(4.dp))
                    Text("全身批量录入", color = colors.accentBlue)
                }
            }
        }

        // 2-column grid of 8 metric cards
        items(metricPairs) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { type ->
                    val latest = latestByType[type.name]
                    val isSelectedForChart = chartType == type
                    MetricOverviewCard(
                        type = type,
                        latest = latest,
                        isSelected = isSelectedForChart,
                        modifier = Modifier.weight(1f),
                        onClickCard = { viewModel.selectMetricForChart(type) },
                        onClickQuickAdd = {
                            viewModel.selectMetricForChart(type)
                            quickLogType = type
                        }
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // Trend chart card
        item {
            Spacer(Modifier.height(4.dp))
            StatsCard(
                title = "${chartType.label}趋势",
                trailing = if (chartType == MetricType.WEIGHT) "含 7 日移动均线" else "缺失日期直接连线"
            ) {
                if (chartType.supportedConditions.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chartType.supportedConditions.forEach { cond ->
                            GymGoChip(
                                text = cond.label,
                                selected = chartCondition == cond,
                                onClick = { viewModel.selectCondition(cond) }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                DateLineChart(
                    series = chartSeries,
                    unit = chartType.unit,
                    emptyText = "暂无「${chartType.label} · ${chartCondition.label}」记录"
                )
            }
        }

        // Recent records for selected metric & condition
        if (recentForSelected.isNotEmpty()) {
            item {
                Text(
                    text = "最近记录（${chartType.label} · ${chartCondition.label}）",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(recentForSelected, key = { it.id }) { row ->
                val date = DateUtils.millisToLocalDate(row.timestamp)
                val side = runCatching { BodySide.valueOf(row.side) }.getOrDefault(BodySide.NONE)
                val quality = SleepQuality.fromString(row.quality)
                val valueStr = if (chartType == MetricType.SLEEP) {
                    DateUtils.formatSleepHours(row.value)
                } else {
                    "${DateUtils.formatNumber(row.value)} ${chartType.unit}"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = valueStr,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                if (side != BodySide.NONE) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(side.label, style = MaterialTheme.typography.labelSmall, color = colors.accentBlue)
                                }
                                if (quality != null) {
                                    Spacer(Modifier.width(6.dp))
                                    Text("质量：${quality.label}", style = MaterialTheme.typography.labelSmall, color = colors.accentPurple)
                                }
                            }
                            Text(
                                text = DateUtils.formatIso(date) + (if (row.note.isNotBlank()) " · ${row.note}" else ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        IconButton(onClick = { viewModel.deleteMetric(row.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    quickLogType?.let { type ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { quickLogType = null },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            QuickMetricSheetContent(
                type = type,
                onDismiss = { quickLogType = null },
                onSaveSingle = { value, cond, quality, note ->
                    viewModel.logSingle(type, value, cond, quality, note)
                    viewModel.selectMetricForChart(type)
                    viewModel.selectCondition(cond)
                    quickLogType = null
                },
                onSaveBilateral = { left, right, cond, note ->
                    viewModel.logBilateral(type, left, right, cond, note)
                    viewModel.selectMetricForChart(type)
                    viewModel.selectCondition(cond)
                    quickLogType = null
                }
            )
        }
    }

    if (showBatchSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBatchSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            BatchMeasureSheetContent(
                onDismiss = { showBatchSheet = false },
                onSave = { entries ->
                    viewModel.logBatch(entries)
                    showBatchSheet = false
                }
            )
        }
    }
}

@Composable
private fun MetricOverviewCard(
    type: MetricType,
    latest: BodyMetricEntity?,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClickCard: () -> Unit,
    onClickQuickAdd: () -> Unit
) {
    val colors = GymGoTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) colors.surfaceElevated else colors.surface,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.accentGreen else colors.outlineSubtle),
        modifier = modifier.clickable(onClick = onClickCard)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(type.label, style = MaterialTheme.typography.titleSmall, color = colors.textSecondary)
                IconButton(
                    onClick = onClickQuickAdd,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "速录 ${type.label}",
                        tint = colors.accentGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            if (latest == null) {
                Text("--", fontFamily = FontFamily.Monospace, fontSize = 20.sp, color = colors.textMuted)
                Text("未记录", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            } else {
                val valStr = if (type == MetricType.SLEEP) {
                    DateUtils.formatSleepHours(latest.value)
                } else {
                    "${DateUtils.formatNumber(latest.value)} ${type.unit}"
                }
                Text(
                    text = valStr,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = colors.textPrimary
                )
                val cond = runCatching { MetricCondition.valueOf(latest.condition) }.getOrDefault(MetricCondition.NONE)
                val side = runCatching { BodySide.valueOf(latest.side) }.getOrDefault(BodySide.NONE)
                val rel = DateUtils.relativeDaysLabel(DateUtils.millisToLocalDate(latest.timestamp))
                val meta = buildList {
                    if (side != BodySide.NONE) add(side.shortLabel)
                    if (cond != MetricCondition.NONE) add(cond.label)
                    add(rel)
                }.joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            }
        }
    }
}

@Composable
private fun QuickMetricSheetContent(
    type: MetricType,
    onDismiss: () -> Unit,
    onSaveSingle: (Double, MetricCondition, SleepQuality?, String) -> Unit,
    onSaveBilateral: (Double?, Double?, MetricCondition, String) -> Unit
) {
    val colors = GymGoTheme.colors
    var condition by remember { mutableStateOf(type.defaultCondition) }
    var valueText by remember { mutableStateOf("") }
    var leftText by remember { mutableStateOf("") }
    var rightText by remember { mutableStateOf("") }
    var sleepHoursText by remember { mutableStateOf("7") }
    var sleepMinsText by remember { mutableStateOf("30") }
    var sleepQuality by remember { mutableStateOf<SleepQuality?>(SleepQuality.GOOD) }
    var note by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("记录 ${type.label}", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)

        if (type.supportedConditions.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                type.supportedConditions.forEach { cond ->
                    GymGoChip(
                        text = cond.label,
                        selected = condition == cond,
                        onClick = { condition = cond }
                    )
                }
            }
        }

        when {
            type == MetricType.SLEEP -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = sleepHoursText,
                        onValueChange = { sleepHoursText = it.filter(Char::isDigit) },
                        label = { Text("小时") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sleepMinsText,
                        onValueChange = { sleepMinsText = it.filter(Char::isDigit) },
                        label = { Text("分钟") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("主观睡眠质量（可选）", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SleepQuality.entries.forEach { q ->
                        GymGoChip(
                            text = q.label,
                            selected = sleepQuality == q,
                            onClick = { sleepQuality = if (sleepQuality == q) null else q },
                            accentColor = colors.accentPurple
                        )
                    }
                }
            }

            type.isBilateral -> {
                Text("可仅填单侧直接保存", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = leftText,
                        onValueChange = { leftText = it },
                        label = { Text("左侧 (${type.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rightText,
                        onValueChange = { rightText = it },
                        label = { Text("右侧 (${type.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            else -> {
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text("${type.label} (${type.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("备注（可选）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        val canSave = when {
            type == MetricType.SLEEP -> ((sleepHoursText.toIntOrNull() ?: 0) + (sleepMinsText.toIntOrNull() ?: 0)) > 0
            type.isBilateral -> leftText.toDoubleOrNull() != null || rightText.toDoubleOrNull() != null
            else -> valueText.toDoubleOrNull() != null
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = canSave,
                onClick = {
                    when {
                        type == MetricType.SLEEP -> {
                            val h = (sleepHoursText.toIntOrNull() ?: 0).coerceAtLeast(0)
                            val m = (sleepMinsText.toIntOrNull() ?: 0).coerceIn(0, 59)
                            onSaveSingle(h + m / 60.0, MetricCondition.NONE, sleepQuality, note)
                        }
                        type.isBilateral -> {
                            onSaveBilateral(leftText.toDoubleOrNull(), rightText.toDoubleOrNull(), condition, note)
                        }
                        else -> {
                            valueText.toDoubleOrNull()?.let { onSaveSingle(it, condition, null, note) }
                        }
                    }
                }
            ) { Text("保存") }
        }
    }
}

@Composable
private fun BatchMeasureSheetContent(
    onDismiss: () -> Unit,
    onSave: (List<BodyMetricEntity>) -> Unit
) {
    val colors = GymGoTheme.colors
    var weightWaistCond by remember { mutableStateOf(MetricCondition.FASTED) }
    var limbCond by remember { mutableStateOf(MetricCondition.RELAXED) }
    val inputs = remember { mutableStateMapOf<String, String>() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("全身批量录入", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
        Text("仅保存已填写的项目，空白项自动跳过。", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("体重/腰围：", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary, modifier = Modifier.align(Alignment.CenterVertically))
            listOf(MetricCondition.FASTED, MetricCondition.NON_FASTED).forEach { c ->
                GymGoChip(text = c.label, selected = weightWaistCond == c, onClick = { weightWaistCond = c })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("围度状态：", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary, modifier = Modifier.align(Alignment.CenterVertically))
            listOf(MetricCondition.RELAXED, MetricCondition.FLEXED, MetricCondition.PUMPED).forEach { c ->
                GymGoChip(text = c.label, selected = limbCond == c, onClick = { limbCond = c })
            }
        }

        MetricType.entries.filter { it != MetricType.SLEEP }.forEach { type ->
            if (type.isBilateral) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val lk = "${type.name}_L"
                    val rk = "${type.name}_R"
                    OutlinedTextField(
                        value = inputs[lk].orEmpty(),
                        onValueChange = { inputs[lk] = it },
                        label = { Text("${type.label}(左) ${type.unit}") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = inputs[rk].orEmpty(),
                        onValueChange = { inputs[rk] = it },
                        label = { Text("${type.label}(右) ${type.unit}") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                OutlinedTextField(
                    value = inputs[type.name].orEmpty(),
                    onValueChange = { inputs[type.name] = it },
                    label = { Text("${type.label} (${type.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                val now = System.currentTimeMillis()
                val entries = mutableListOf<BodyMetricEntity>()
                MetricType.entries.filter { it != MetricType.SLEEP }.forEach { type ->
                    val cond = if (type == MetricType.WEIGHT || type == MetricType.WAIST) weightWaistCond else limbCond
                    if (type.isBilateral) {
                        inputs["${type.name}_L"]?.toDoubleOrNull()?.let { v ->
                            entries += BodyMetricEntity(timestamp = now, metricType = type.name, side = BodySide.LEFT.name, condition = cond.name, value = v)
                        }
                        inputs["${type.name}_R"]?.toDoubleOrNull()?.let { v ->
                            entries += BodyMetricEntity(timestamp = now, metricType = type.name, side = BodySide.RIGHT.name, condition = cond.name, value = v)
                        }
                    } else {
                        inputs[type.name]?.toDoubleOrNull()?.let { v ->
                            entries += BodyMetricEntity(timestamp = now, metricType = type.name, side = BodySide.NONE.name, condition = cond.name, value = v)
                        }
                    }
                }
                if (entries.isNotEmpty()) onSave(entries) else onDismiss()
            }) { Text("批量保存") }
        }
    }
}
