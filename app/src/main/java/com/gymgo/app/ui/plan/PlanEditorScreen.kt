package com.gymgo.app.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymgo.app.data.db.PlanCycleEntity
import com.gymgo.app.data.model.CardioPreset
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.data.model.PlanCycleJson
import com.gymgo.app.data.model.PlanDayJson
import com.gymgo.app.data.model.PlanExerciseJson
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.domain.ExerciseLibrary
import com.gymgo.app.ui.components.GymGoChip
import com.gymgo.app.ui.theme.GymGoTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset

private enum class DatePickTarget { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanEditorScreen(
    initialDraft: PlanCycleJson,
    editingCycleId: Long?,
    viewModel: PlanViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val colors = GymGoTheme.colors
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var title by remember(initialDraft, editingCycleId) { mutableStateOf(initialDraft.title) }
    var startDate by remember(initialDraft, editingCycleId) { mutableStateOf(initialDraft.startDate) }
    var endDate by remember(initialDraft, editingCycleId) { mutableStateOf(initialDraft.endDate) }
    var desc by remember(initialDraft, editingCycleId) { mutableStateOf(initialDraft.desc) }

    var days by remember(initialDraft, editingCycleId) {
        mutableStateOf(normalizeSevenDays(initialDraft.days))
    }
    var selectedDow by remember(initialDraft, editingCycleId) { mutableIntStateOf(1) }

    var overlappingCycles by remember { mutableStateOf<List<PlanCycleEntity>>(emptyList()) }

    // Exercise dialog state: Pair(isVisible, editingIndexOrNull)
    var showExerciseDialog by remember { mutableStateOf(false) }
    var editingExerciseIndex by remember { mutableStateOf<Int?>(null) }

    var pickingDateTarget by remember { mutableStateOf<DatePickTarget?>(null) }

    fun buildDraft(): PlanCycleJson = PlanCycleJson(
        title = title,
        desc = desc,
        startDate = startDate,
        endDate = endDate,
        days = days
    )

    fun updateSelectedDay(transform: (PlanDayJson) -> PlanDayJson) {
        days = days.map { day ->
            if (day.dayOfWeek == selectedDow) transform(day) else day
        }
    }

    val selectedDay = days.firstOrNull { it.dayOfWeek == selectedDow }
        ?: PlanDayJson(dayOfWeek = selectedDow, title = "${DateUtils.dayOfWeekLabel(selectedDow)}训练")

    val parsedStart = DateUtils.parseIso(startDate)
    val parsedEnd = DateUtils.parseIso(endDate)
    val dateHint = when {
        startDate.isNotBlank() && parsedStart == null -> "开始日期格式需为 yyyy-MM-dd"
        endDate.isNotBlank() && parsedEnd == null -> "结束日期格式需为 yyyy-MM-dd"
        parsedStart != null && parsedEnd != null && parsedEnd.isBefore(parsedStart) -> "结束日期不能早于开始日期"
        parsedStart != null && parsedEnd != null -> "周期共 ${DateUtils.daysBetween(parsedStart, parsedEnd) + 1} 天"
        else -> null
    }
    val hasDateError = (startDate.isNotBlank() && parsedStart == null) ||
        (endDate.isNotBlank() && parsedEnd == null) ||
        (parsedStart != null && parsedEnd != null && parsedEnd.isBefore(parsedStart))

    Scaffold(
        containerColor = colors.bg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = colors.textPrimary
                        )
                    }
                },
                title = {
                    Text(
                        text = if (editingCycleId != null) "编辑计划" else "新建 / 复制计划",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    Button(
                        onClick = {
                            val draft = buildDraft()
                            viewModel.checkOverlapAndSave(
                                draft = draft,
                                existingCycleId = editingCycleId,
                                forceOverlap = false,
                                onOverlap = { overlaps ->
                                    overlappingCycles = overlaps
                                },
                                onSaved = onSaved,
                                onError = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentGreen,
                            contentColor = colors.onAccentGreen
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text("保存", fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.bg,
                    titleContentColor = colors.textPrimary
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "周期信息",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("计划名称 *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = startDate,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("开始日期") },
                                    placeholder = { Text("yyyy-MM-dd") },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = "选择开始日期",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    singleLine = true,
                                    isError = startDate.isNotBlank() && parsedStart == null,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { pickingDateTarget = DatePickTarget.START }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = endDate,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("结束日期") },
                                    placeholder = { Text("yyyy-MM-dd") },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = "选择结束日期",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    singleLine = true,
                                    isError = (endDate.isNotBlank() && parsedEnd == null) ||
                                        (parsedStart != null && parsedEnd != null && parsedEnd.isBefore(parsedStart)),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { pickingDateTarget = DatePickTarget.END }
                                )
                            }
                        }
                        if (dateHint != null) {
                            Text(
                                text = dateHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasDateError) colors.dangerRed else colors.accentAmber
                            )
                        }
                        OutlinedTextField(
                            value = desc,
                            onValueChange = { desc = it },
                            label = { Text("计划说明 / 注意事项") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                DaySelectorRow(
                    days = days,
                    selectedDow = selectedDow,
                    onSelectDay = { selectedDow = it }
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${DateUtils.dayOfWeekLabel(selectedDow)}安排",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (selectedDay.isRestDay) "当前为休息日，不安排动作" else "训练日，可编排动作顺序与目标",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "休息日",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selectedDay.isRestDay) colors.accentBlue else colors.textSecondary
                                )
                                Switch(
                                    checked = selectedDay.isRestDay,
                                    onCheckedChange = { checked ->
                                        updateSelectedDay { current ->
                                            val updatedTitle = when {
                                                checked && (current.title.isBlank() || current.title.endsWith("训练")) -> "休息日"
                                                !checked && current.title == "休息日" -> "${DateUtils.dayOfWeekLabel(selectedDow)}训练"
                                                else -> current.title
                                            }
                                            current.copy(isRestDay = checked, title = updatedTitle)
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = colors.onAccentBlue,
                                        checkedTrackColor = colors.accentBlue,
                                        uncheckedThumbColor = colors.textSecondary,
                                        uncheckedTrackColor = colors.surfaceHighest
                                    )
                                )
                            }
                        }

                        OutlinedTextField(
                            value = selectedDay.title,
                            onValueChange = { newTitle ->
                                updateSelectedDay { it.copy(title = newTitle) }
                            },
                            label = { Text("当日标题") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = selectedDay.summary,
                            onValueChange = { newSummary ->
                                updateSelectedDay { it.copy(summary = newSummary) }
                            },
                            label = { Text("当日摘要（如 胸 / 背 / 肩）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (!selectedDay.isRestDay) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "训练动作（${selectedDay.exercises.size}）",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = {
                                editingExerciseIndex = null
                                showExerciseDialog = true
                            },
                            border = BorderStroke(1.dp, colors.accentGreen.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colors.accentGreen
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("添加动作", color = colors.accentGreen)
                        }
                    }
                }

                if (selectedDay.exercises.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "当天还没有添加训练动作",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                                Button(
                                    onClick = {
                                        editingExerciseIndex = null
                                        showExerciseDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accentGreen,
                                        contentColor = colors.onAccentGreen
                                    )
                                ) {
                                    Text("+ 添加动作", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = selectedDay.exercises,
                        key = { idx, ex -> "${selectedDow}_${idx}_${ex.name}" }
                    ) { index, exercise ->
                        PlanExerciseItemCard(
                            index = index,
                            totalCount = selectedDay.exercises.size,
                            exercise = exercise,
                            onMoveUp = {
                                if (index > 0) {
                                    updateSelectedDay { day ->
                                        val mutable = day.exercises.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index - 1, item)
                                        day.copy(exercises = mutable)
                                    }
                                }
                            },
                            onMoveDown = {
                                if (index < selectedDay.exercises.lastIndex) {
                                    updateSelectedDay { day ->
                                        val mutable = day.exercises.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index + 1, item)
                                        day.copy(exercises = mutable)
                                    }
                                }
                            },
                            onEdit = {
                                editingExerciseIndex = index
                                showExerciseDialog = true
                            },
                            onDelete = {
                                updateSelectedDay { day ->
                                    val mutable = day.exercises.toMutableList()
                                    if (index in mutable.indices) {
                                        mutable.removeAt(index)
                                    }
                                    day.copy(exercises = mutable)
                                }
                            }
                        )
                    }

                    item {
                        OutlinedButton(
                            onClick = {
                                editingExerciseIndex = null
                                showExerciseDialog = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, colors.outlineSubtle)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = colors.accentGreen
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("添加动作", color = colors.accentGreen)
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showExerciseDialog) {
        val editIdx = editingExerciseIndex
        val initialExercise = editIdx?.let { selectedDay.exercises.getOrNull(it) }
        PlanExerciseEditorDialog(
            initialExercise = initialExercise,
            onDismiss = {
                showExerciseDialog = false
                editingExerciseIndex = null
            },
            onConfirm = { updatedExercise ->
                updateSelectedDay { day ->
                    val mutable = day.exercises.toMutableList()
                    if (editIdx != null && editIdx in mutable.indices) {
                        mutable[editIdx] = updatedExercise
                    } else {
                        mutable.add(updatedExercise)
                    }
                    day.copy(exercises = mutable)
                }
                showExerciseDialog = false
                editingExerciseIndex = null
            }
        )
    }

    val activeDateTarget = pickingDateTarget
    if (activeDateTarget != null) {
        key(activeDateTarget) {
            val currentDate = when (activeDateTarget) {
                DatePickTarget.START -> parsedStart ?: DateUtils.today()
                DatePickTarget.END -> parsedEnd ?: parsedStart ?: DateUtils.today()
            }
            val initialUtcMillis = currentDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

            DatePickerDialog(
                onDismissRequest = { pickingDateTarget = null },
                colors = DatePickerDefaults.colors(containerColor = colors.surface),
                dismissButton = {
                    TextButton(onClick = { pickingDateTarget = null }) {
                        Text("取消", color = colors.textSecondary)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val selectedMillis = datePickerState.selectedDateMillis
                            if (selectedMillis != null) {
                                val pickedDate = Instant.ofEpochMilli(selectedMillis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()
                                val formatted = DateUtils.formatIso(pickedDate)
                                when (activeDateTarget) {
                                    DatePickTarget.START -> startDate = formatted
                                    DatePickTarget.END -> endDate = formatted
                                }
                            }
                            pickingDateTarget = null
                        }
                    ) {
                        Text("确定", color = colors.accentGreen)
                    }
                }
            ) {
                DatePicker(
                    state = datePickerState,
                    colors = DatePickerDefaults.colors(
                        containerColor = colors.surface,
                        titleContentColor = colors.textSecondary,
                        headlineContentColor = colors.textPrimary,
                        weekdayContentColor = colors.textSecondary,
                        subheadContentColor = colors.textSecondary,
                        yearContentColor = colors.textPrimary,
                        currentYearContentColor = colors.accentGreen,
                        selectedYearContentColor = colors.onAccentGreen,
                        selectedYearContainerColor = colors.accentGreen,
                        dayContentColor = colors.textPrimary,
                        selectedDayContentColor = colors.onAccentGreen,
                        selectedDayContainerColor = colors.accentGreen,
                        todayContentColor = colors.accentGreen,
                        todayDateBorderColor = colors.accentGreen
                    )
                )
            }
        }
    }

    if (overlappingCycles.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { overlappingCycles = emptyList() },
            containerColor = colors.surface,
            title = {
                Text("日期存在重叠", style = MaterialTheme.typography.titleMedium, color = colors.accentAmber)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "当前计划的日期范围与以下已有计划重叠：",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    overlappingCycles.forEach { cycle ->
                        Text(
                            text = "• ${cycle.title}（${cycle.startDate} ~ ${cycle.endDate}）",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = "确定仍要保存并覆盖日期重叠吗？",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { overlappingCycles = emptyList() }) {
                    Text("返回修改", color = colors.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val draft = buildDraft()
                        overlappingCycles = emptyList()
                        viewModel.checkOverlapAndSave(
                            draft = draft,
                            existingCycleId = editingCycleId,
                            forceOverlap = true,
                            onOverlap = {},
                            onSaved = onSaved,
                            onError = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                ) {
                    Text("仍要保存")
                }
            }
        )
    }
}

@Composable
private fun DaySelectorRow(
    days: List<PlanDayJson>,
    selectedDow: Int,
    onSelectDay: (Int) -> Unit
) {
    val colors = GymGoTheme.colors
    val dayMap = remember(days) { days.associateBy { it.dayOfWeek } }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (dow in 1..7) {
                val day = dayMap[dow]
                val isSelected = dow == selectedDow
                val isTrainingDay = day?.isRestDay == false
                val bgColor = when {
                    isSelected -> colors.accentGreenContainer
                    else -> colors.surfaceElevated
                }
                val borderColor = when {
                    isSelected -> colors.accentGreen
                    else -> colors.outlineSubtle
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bgColor,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectDay(dow) }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = DateUtils.dayOfWeekLabel(dow),
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) colors.accentGreen else colors.textPrimary,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isTrainingDay) colors.accentGreen else colors.textMuted.copy(alpha = 0.25f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanExerciseItemCard(
    index: Int,
    totalCount: Int,
    exercise: PlanExerciseJson,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = GymGoTheme.colors
    val isCardio = exercise.type.equals(ExerciseType.CARDIO.name, ignoreCase = true)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${index + 1}. ${exercise.name}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isCardio) colors.accentBlueContainer else colors.accentGreenContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isCardio) ExerciseType.CARDIO.label else ExerciseType.STRENGTH.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCardio) colors.accentBlue else colors.accentGreen
                    )
                }
                if (exercise.targetMuscle.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.surfaceHighest)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = exercise.targetMuscle,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            val detailLine = if (isCardio) {
                val preset = exercise.cardioPreset
                buildList {
                    val mins = ((preset?.durationSec ?: 1200) / 60).coerceAtLeast(1)
                    add("时长 $mins 分钟")
                    preset?.inclinePct?.let { add("坡度 ${DateUtils.formatNumber(it)}%") }
                    preset?.speedKmh?.let { add("速度 ${DateUtils.formatNumber(it)} km/h") }
                    preset?.targetHrHint?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" · ")
            } else {
                buildList {
                    add("${exercise.targetSets} 组 × ${exercise.repRange.ifBlank { "-" }}")
                    if (exercise.targetRir.isNotBlank()) add("RIR ${exercise.targetRir}")
                    exercise.defaultWeightKg?.let { add("${DateUtils.formatWeight(it)} kg") }
                    val restText = when {
                        !exercise.setRestSeconds.isNullOrEmpty() -> "休 ${exercise.setRestSeconds.joinToString("/")}s"
                        (exercise.restSeconds ?: 0) > 0 -> "休 ${exercise.restSeconds}s"
                        else -> "休 默认兜底"
                    }
                    add(restText)
                }.joinToString(" · ")
            }

            Text(
                text = detailLine,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accentAmber
            )

            if (exercise.cue.isNotBlank()) {
                Text(
                    text = "要点：${exercise.cue}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = colors.outlineSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = index > 0
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "上移",
                        tint = if (index > 0) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f)
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = index < totalCount - 1
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "下移",
                        tint = if (index < totalCount - 1) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f)
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "编辑动作",
                        tint = colors.accentBlue
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "删除动作",
                        tint = colors.dangerRed
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanExerciseEditorDialog(
    initialExercise: PlanExerciseJson?,
    onDismiss: () -> Unit,
    onConfirm: (PlanExerciseJson) -> Unit
) {
    val colors = GymGoTheme.colors
    val isEditing = initialExercise != null
    val initialType = if (initialExercise?.type.equals(ExerciseType.CARDIO.name, ignoreCase = true)) {
        ExerciseType.CARDIO
    } else {
        ExerciseType.STRENGTH
    }

    var type by remember(initialExercise) { mutableStateOf(initialType) }
    var name by remember(initialExercise) { mutableStateOf(initialExercise?.name.orEmpty()) }
    var targetMuscle by remember(initialExercise) { mutableStateOf(initialExercise?.targetMuscle.orEmpty()) }
    var targetSetsText by remember(initialExercise) {
        mutableStateOf((initialExercise?.targetSets ?: 3).toString())
    }
    var repRange by remember(initialExercise) { mutableStateOf(initialExercise?.repRange ?: "8-12") }
    var targetRir by remember(initialExercise) { mutableStateOf(initialExercise?.targetRir ?: "2") }
    var defaultWeightText by remember(initialExercise) {
        mutableStateOf(initialExercise?.defaultWeightKg?.let { DateUtils.formatWeight(it) }.orEmpty())
    }
    var restSecondsText by remember(initialExercise) {
        mutableStateOf(initialExercise?.restSeconds?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var setRestSecondsText by remember(initialExercise) {
        mutableStateOf(initialExercise?.setRestSeconds?.joinToString(",").orEmpty())
    }
    var cue by remember(initialExercise) { mutableStateOf(initialExercise?.cue.orEmpty()) }

    val initialCardio = initialExercise?.cardioPreset
    var durationMinText by remember(initialExercise) {
        mutableStateOf(((initialCardio?.durationSec ?: 1200) / 60).coerceAtLeast(1).toString())
    }
    var inclinePctText by remember(initialExercise) {
        mutableStateOf(initialCardio?.inclinePct?.let { DateUtils.formatNumber(it) }.orEmpty())
    }
    var speedKmhText by remember(initialExercise) {
        mutableStateOf(initialCardio?.speedKmh?.let { DateUtils.formatNumber(it) }.orEmpty())
    }
    var targetHrHint by remember(initialExercise) {
        mutableStateOf(initialCardio?.targetHrHint.orEmpty())
    }

    val suggestions = remember(name, type) {
        ExerciseLibrary.search(name, type, limit = 15)
    }
    val showSuggestions = suggestions.isNotEmpty() &&
        suggestions.none { it.name.equals(name.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = if (isEditing) "编辑训练动作" else "添加训练动作",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GymGoChip(
                        text = "力量训练",
                        selected = type == ExerciseType.STRENGTH,
                        onClick = { type = ExerciseType.STRENGTH }
                    )
                    GymGoChip(
                        text = "有氧训练",
                        selected = type == ExerciseType.CARDIO,
                        onClick = { type = ExerciseType.CARDIO },
                        accentColor = colors.accentBlue
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("动作名称 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showSuggestions) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "动作库建议（点选自动填充，也可直接自定义）",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                            suggestions.forEachIndexed { idx, ex ->
                                if (idx > 0) {
                                    HorizontalDivider(color = colors.outlineSubtle.copy(alpha = 0.6f))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            name = ex.name
                                            targetMuscle = ex.primary.label
                                            repRange = ex.defaultRepRange
                                            restSecondsText = ex.defaultRestSeconds.toString()
                                            cue = ex.cue
                                            if (ex.type == ExerciseType.CARDIO) {
                                                ex.cardioPreset?.let { preset ->
                                                    durationMinText = (preset.durationSec / 60).coerceAtLeast(1).toString()
                                                    inclinePctText = preset.inclinePct?.let { DateUtils.formatNumber(it) }.orEmpty()
                                                    speedKmhText = preset.speedKmh?.let { DateUtils.formatNumber(it) }.orEmpty()
                                                    targetHrHint = preset.targetHrHint
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = ex.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(colors.surfaceHighest)
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = ex.primary.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (ex.type == ExerciseType.CARDIO) colors.accentBlue else colors.accentGreen
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = targetMuscle,
                    onValueChange = { targetMuscle = it },
                    label = { Text("目标肌群（如 胸 / 背 / 腿 / 有氧）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (type == ExerciseType.STRENGTH) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetSetsText,
                            onValueChange = { targetSetsText = it.filter(Char::isDigit) },
                            label = { Text("目标组数") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = repRange,
                            onValueChange = { repRange = it },
                            label = { Text("次数范围") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetRir,
                            onValueChange = { targetRir = it },
                            label = { Text("目标 RIR") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = defaultWeightText,
                            onValueChange = { defaultWeightText = it },
                            label = { Text("默认重量 (kg)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = restSecondsText,
                        onValueChange = { restSecondsText = it.filter(Char::isDigit) },
                        label = { Text("组间休息 (秒，留空用默认兜底)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = setRestSecondsText,
                        onValueChange = { setRestSecondsText = it },
                        label = { Text("分每组休息(可选，如 180,150,120)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = durationMinText,
                            onValueChange = { durationMinText = it.filter(Char::isDigit) },
                            label = { Text("时长 (分钟)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = inclinePctText,
                            onValueChange = { inclinePctText = it },
                            label = { Text("坡度 (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = speedKmhText,
                            onValueChange = { speedKmhText = it },
                            label = { Text("速度 (km/h)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = targetHrHint,
                            onValueChange = { targetHrHint = it },
                            label = { Text("心率提示") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = cue,
                    onValueChange = { cue = it },
                    label = { Text("动作要点 / 提示") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.textSecondary)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val isCardio = type == ExerciseType.CARDIO
                    val cardioPreset = if (isCardio) {
                        CardioPreset(
                            durationSec = (durationMinText.toIntOrNull() ?: 20).coerceAtLeast(1) * 60,
                            inclinePct = inclinePctText.toDoubleOrNull(),
                            speedKmh = speedKmhText.toDoubleOrNull(),
                            targetHrHint = targetHrHint.trim()
                        )
                    } else {
                        null
                    }
                    onConfirm(
                        PlanExerciseJson(
                            name = name.trim(),
                            type = type.name,
                            targetMuscle = targetMuscle.trim(),
                            targetSets = if (isCardio) 1 else (targetSetsText.toIntOrNull() ?: 3).coerceAtLeast(1),
                            repRange = if (isCardio) "" else repRange.trim().ifBlank { "8-12" },
                            targetRir = if (isCardio) "" else targetRir.trim(),
                            defaultWeightKg = if (isCardio) null else defaultWeightText.toDoubleOrNull(),
                            restSeconds = if (isCardio) null else restSecondsText.toIntOrNull()?.takeIf { it > 0 }?.coerceIn(15, 600),
                            setRestSeconds = if (isCardio) null else DateUtils.parseSetRestSecondsInput(setRestSecondsText),
                            cardioPreset = cardioPreset,
                            cue = cue.trim(),
                            alternatives = initialExercise?.alternatives.orEmpty()
                        )
                    )
                }
            ) {
                Text(if (isEditing) "确定" else "添加")
            }
        }
    )
}

private fun normalizeSevenDays(source: List<PlanDayJson>): List<PlanDayJson> {
    val byDow = source.associateBy { it.dayOfWeek }
    return (1..7).map { dow ->
        byDow[dow] ?: PlanDayJson(
            dayOfWeek = dow,
            title = "休息日",
            summary = "",
            isRestDay = true
        )
    }
}
