package com.gymgo.app.ui.today

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymgo.app.data.db.LoggedExerciseEntity
import com.gymgo.app.data.db.LoggedExerciseWithSets
import com.gymgo.app.data.db.LoggedSetEntity
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.data.model.decodeAlternatives
import com.gymgo.app.data.model.decodeCardioPreset
import com.gymgo.app.data.prefs.SetCheckMode
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.shortcut.LekeLaunchOutcome
import com.gymgo.app.shortcut.LekeLauncher
import com.gymgo.app.shortcut.LekeTarget
import com.gymgo.app.ui.components.ExerciseWeightRepsSheet
import com.gymgo.app.ui.theme.GymGoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private data class SetSheetTarget(
    val item: LoggedExerciseWithSets,
    val initialSetId: Long?,
    val completeOnConfirm: Boolean
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    snackbarHostState: SnackbarHostState,
    onNavigateToPlans: () -> Unit
) {
    val colors = GymGoTheme.colors
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val lazyListState = rememberLazyListState()

    // Dialog states
    var showPlanDesc by remember { mutableStateOf(false) }
    var showAddExerciseAt by remember { mutableStateOf<Int?>(null) }
    var showAddExerciseDefault by remember { mutableStateOf(false) }
    var editingExercise by remember { mutableStateOf<LoggedExerciseEntity?>(null) }
    var swappingExercise by remember { mutableStateOf<LoggedExerciseWithSets?>(null) }
    var confirmDeleteExercise by remember { mutableStateOf<LoggedExerciseWithSets?>(null) }

    // Unified modern bottom sheet: supports uniform & per-set weight/reps/rest + optional check-on-confirm
    var weightRepsSheetTarget by remember { mutableStateOf<SetSheetTarget?>(null) }
    var cardioManualTarget by remember { mutableStateOf<Pair<String, LoggedSetEntity>?>(null) }

    // Local list state driven smoothly by sh.calvin.reorderable without mid-drag Room jitter
    var localOrder by remember { mutableStateOf<List<LoggedExerciseWithSets>>(emptyList()) }
    var isAnyDragging by remember { mutableStateOf(false) }

    LaunchedEffect(state.exercises, isAnyDragging) {
        if (!isAnyDragging) {
            localOrder = state.exercises
        }
    }

    val reorderableLazyListState = rememberReorderableLazyListState(lazyListState) { from, to ->
        val fromIdx = from.index
        val toIdx = to.index
        if (fromIdx in localOrder.indices && toIdx in localOrder.indices && fromIdx != toIdx) {
            localOrder = localOrder.toMutableList().apply {
                add(toIdx, removeAt(fromIdx))
            }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // Daily note with debounce save
    var noteDraft by remember(state.selectedDate, state.session?.session?.id) {
        mutableStateOf(state.session?.session?.note ?: "")
    }
    LaunchedEffect(state.session?.session?.note) {
        val remote = state.session?.session?.note ?: ""
        if (remote != noteDraft && remote.isNotEmpty() && noteDraft.isEmpty()) {
            noteDraft = remote
        }
    }
    LaunchedEffect(noteDraft, state.selectedDate) {
        delay(500L)
        if (noteDraft != (state.session?.session?.note ?: "")) {
            viewModel.updateNote(noteDraft)
        }
    }

    fun requestDelete(item: LoggedExerciseWithSets) {
        if (item.isStarted) {
            confirmDeleteExercise = item
        } else {
            viewModel.deleteExercise(item)
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "已删除 ${item.exercise.name}",
                    actionLabel = "撤销",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    viewModel.undoDeleteExercise()
                }
            }
        }
    }

    fun launchLeke(target: LekeTarget, fallbackUri: String) {
        when (LekeLauncher.launch(context, target, fallbackUri)) {
            LekeLaunchOutcome.LAUNCHED_WITH_AUTO_CLICK -> Unit
            LekeLaunchOutcome.LAUNCHED_MAIN_ONLY -> {
                scope.launch {
                    snackbarHostState.showSnackbar("已直接打开乐刻主页；在设置中开启无障碍可自动直达「${target.label}」")
                }
            }
            LekeLaunchOutcome.NOT_INSTALLED -> {
                scope.launch {
                    snackbarHostState.showSnackbar("未检测到乐刻运动 App")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        TodayTopBar(
            selectedDate = state.selectedDate,
            planTitle = state.activeCycle?.cycle?.title,
            dayTitle = state.session?.session?.title
                ?: state.matchedPlanDay?.day?.title
                ?: "未安排计划",
            completedSets = state.completedWorkingSets,
            totalSets = state.totalWorkingSets,
            hasPlanDesc = state.activeCycle != null,
            showLekeShortcuts = state.settings.showLekeShortcuts,
            onOpenLekeDoor = { launchLeke(LekeTarget.OPEN_DOOR, state.settings.lekeDoorUri) },
            onOpenLekeScan = { launchLeke(LekeTarget.SCAN_QR, state.settings.lekeScanUri) },
            onSelectDate = viewModel::selectDate,
            onJumpToday = viewModel::jumpToToday,
            onOpenPlanDesc = { showPlanDesc = true }
        )

        val today = remember { DateUtils.today() }
        val isFuturePlannedNotStarted = state.session == null &&
            state.selectedDate.isAfter(today) &&
            state.matchedPlanDay != null &&
            (!state.matchedPlanDay!!.day.isRestDay || state.matchedPlanDay!!.exercises.isNotEmpty())

        val lastStartedIndex = remember(localOrder) { localOrder.indexOfLast { it.isStarted } }
        val hasStartedAndUnstarted = lastStartedIndex in 0 until (localOrder.size - 1)

        LazyColumn(
            state = lazyListState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (localOrder.isEmpty()) {
                item(key = "empty_state") {
                    EmptyDayCard(
                        isRestDay = state.isRestDayWithoutSession,
                        isFuturePlanned = isFuturePlannedNotStarted,
                        hasActivePlan = state.activeCycle != null,
                        planDayTitle = state.matchedPlanDay?.day?.title,
                        planDaySummary = state.matchedPlanDay?.day?.summary,
                        onStartPlannedNow = viewModel::startPlannedDayNow,
                        onAddExercise = { showAddExerciseDefault = true },
                        onGoToPlans = onNavigateToPlans
                    )
                }
            } else {
                // Exercises start at index 0 so ReorderableItem indices map 1:1 to localOrder
                itemsIndexed(
                    items = localOrder,
                    key = { _, item -> item.exercise.id }
                ) { index, item ->
                    fun moveItem(delta: Int) {
                        val target = (index + delta).coerceIn(0, localOrder.lastIndex)
                        if (target == index) return
                        val mutable = localOrder.toMutableList()
                        mutable.add(target, mutable.removeAt(index))
                        localOrder = mutable
                        viewModel.reorderExercises(mutable.map { it.exercise.id })
                    }

                    ReorderableItem(
                        state = reorderableLazyListState,
                        key = item.exercise.id
                    ) { isDragging ->
                        val elevation by animateDpAsState(if (isDragging) 10.dp else 0.dp, label = "dragElev")
                        val handleModifier = Modifier.draggableHandle(
                            onDragStarted = {
                                isAnyDragging = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragStopped = {
                                isAnyDragging = false
                                viewModel.reorderExercises(localOrder.map { it.exercise.id })
                            }
                        )

                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (hasStartedAndUnstarted && index == lastStartedIndex + 1 && !isDragging) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.outlineSubtle)
                                    Text(
                                        text = " 未开始 ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.outlineSubtle)
                                }
                            }

                            val cardModifier = Modifier
                                .fillMaxWidth()
                                .shadow(elevation, RoundedCornerShape(14.dp))

                            if (item.exercise.type == ExerciseType.CARDIO.name) {
                                CardioExerciseCard(
                                    item = item,
                                    isDragging = isDragging,
                                    canMoveUp = index > 0,
                                    canMoveDown = index < localOrder.lastIndex,
                                    dragHandleModifier = handleModifier,
                                    modifier = cardModifier,
                                    onStartCountdown = { set, sec ->
                                        viewModel.startCardioCountdown(item.exercise, set, sec)
                                    },
                                    onManualLog = { set ->
                                        cardioManualTarget = item.exercise.name to set
                                    },
                                    onEdit = { editingExercise = item.exercise },
                                    onInsertBelow = { showAddExerciseAt = index + 1 },
                                    onMoveUp = { moveItem(-1) },
                                    onMoveDown = { moveItem(1) },
                                    onDelete = { requestDelete(item) }
                                )
                            } else {
                                StrengthExerciseCard(
                                    item = item,
                                    defaultRestSeconds = state.settings.defaultRestSeconds,
                                    lastSessionSummary = state.lastSessionSummaries[item.exercise.name],
                                    isDragging = isDragging,
                                    canMoveUp = index > 0,
                                    canMoveDown = index < localOrder.lastIndex,
                                    dragHandleModifier = handleModifier,
                                    modifier = cardModifier,
                                    onClickExerciseWeight = {
                                        weightRepsSheetTarget = SetSheetTarget(item, null, completeOnConfirm = false)
                                    },
                                    onToggleSet = { set ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (state.settings.setCheckMode == SetCheckMode.CONFIRM_DIALOG) {
                                            weightRepsSheetTarget = SetSheetTarget(item, set.id, completeOnConfirm = true)
                                        } else {
                                            viewModel.toggleSet(item.exercise, set)
                                        }
                                    },
                                    onLongPressSet = { set ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        weightRepsSheetTarget = SetSheetTarget(item, set.id, completeOnConfirm = true)
                                    },
                                    onAddSet = { viewModel.addSet(item.exercise.id) },
                                    onStartRest = {
                                        val nextSet = item.sortedSets.firstOrNull { !it.completed && !it.isWarmup }
                                        val sec = DateUtils.resolveRestSeconds(
                                            setRestSeconds = nextSet?.restSeconds,
                                            exerciseRestSeconds = item.exercise.restSeconds,
                                            defaultRestSeconds = state.settings.defaultRestSeconds
                                        )
                                        viewModel.startManualRestTimer(sec, item.exercise.name)
                                    },
                                    onEdit = { editingExercise = item.exercise },
                                    onSwap = { swappingExercise = item },
                                    onInsertBelow = { showAddExerciseAt = index + 1 },
                                    onMoveUp = { moveItem(-1) },
                                    onMoveDown = { moveItem(1) },
                                    onDelete = { requestDelete(item) }
                                )
                            }
                        }
                    }
                }
            }

            // Add Exercise Button
            item(key = "add_exercise_btn") {
                OutlinedButton(
                    onClick = { showAddExerciseDefault = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.accentGreen.copy(alpha = 0.45f)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.accentGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (hasStartedAndUnstarted) "添加动作（插入未开始区）" else "添加动作",
                        color = colors.accentGreen,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Daily Note
            item(key = "daily_note") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "当日备注",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            placeholder = {
                                Text("记录睡眠体感、疲劳度、关节不适或泵感...", color = colors.textMuted)
                            },
                            minLines = 2,
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accentGreen,
                                unfocusedBorderColor = colors.outlineSubtle,
                                focusedContainerColor = colors.surfaceElevated,
                                unfocusedContainerColor = colors.surfaceElevated
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                        scope.launch {
                                            delay(300L)
                                            val lastIdx = lazyListState.layoutInfo.totalItemsCount - 1
                                            if (lastIdx >= 0) {
                                                lazyListState.animateScrollToItem(lastIdx)
                                            }
                                        }
                                    }
                                }
                        )
                    }
                }
            }
        }
    }

    // --- Dialogs ---
    if (showPlanDesc && state.activeCycle != null) {
        val c = state.activeCycle!!.cycle
        PlanDescDialog(
            title = c.title,
            dateRange = "${c.startDate} ~ ${c.endDate}",
            desc = c.desc,
            onDismiss = { showPlanDesc = false }
        )
    }

    if (showAddExerciseDefault || showAddExerciseAt != null) {
        AddExerciseDialog(
            defaultRestSeconds = state.settings.defaultRestSeconds,
            historyNames = state.historyExerciseNames,
            onDismiss = {
                showAddExerciseDefault = false
                showAddExerciseAt = null
            },
            onConfirm = { input ->
                viewModel.insertExercise(input, insertAtIndex = showAddExerciseAt)
                showAddExerciseDefault = false
                showAddExerciseAt = null
            }
        )
    }

    editingExercise?.let { ex ->
        EditExerciseDialog(
            exercise = ex,
            onDismiss = { editingExercise = null },
            onConfirm = { name, muscle, repRange, rir, rest, cue ->
                viewModel.updateExercise(ex, name, muscle, repRange, rir, rest, cue)
                editingExercise = null
            }
        )
    }

    swappingExercise?.let { item ->
        SwapAlternativeDialog(
            currentName = item.exercise.name,
            currentMuscle = item.exercise.targetMuscle,
            alternatives = decodeAlternatives(item.exercise.alternativesJson),
            onDismiss = { swappingExercise = null },
            onSelect = { alt ->
                viewModel.swapExercise(item, alt)
                swappingExercise = null
            }
        )
    }

    confirmDeleteExercise?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDeleteExercise = null },
            containerColor = colors.surface,
            title = { Text("确认删除动作？", color = colors.textPrimary) },
            text = { Text("「${item.exercise.name}」已有已打卡记录，删除后本次训练的对应组数将一并移除（不会影响原计划）。", color = colors.textSecondary) },
            dismissButton = { TextButton(onClick = { confirmDeleteExercise = null }) { Text("取消") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.dangerRed),
                    onClick = {
                        viewModel.deleteExercise(item)
                        confirmDeleteExercise = null
                    }
                ) { Text("确认删除", color = colors.onDangerRed) }
            }
        )
    }

    // Unified modern ExerciseWeightRepsSheet (uniform & per-set weight/reps/rest + check-on-confirm)
    weightRepsSheetTarget?.let { target ->
        val item = target.item
        ExerciseWeightRepsSheet(
            exerciseName = item.exercise.name,
            repRangeHint = item.exercise.repRange,
            sets = item.sortedSets,
            exerciseRestSeconds = item.exercise.restSeconds,
            defaultRestSeconds = state.settings.defaultRestSeconds,
            initialSelectedSetId = target.initialSetId,
            completeOnConfirm = target.completeOnConfirm,
            onDismiss = { weightRepsSheetTarget = null },
            onApplyUniform = { w, reps, updateRest, restSec, includeCompleted ->
                viewModel.updateExerciseWeightAndReps(
                    loggedExerciseId = item.exercise.id,
                    weightKg = w,
                    reps = reps,
                    updateRest = updateRest,
                    restSeconds = restSec,
                    includeCompleted = includeCompleted
                )
                weightRepsSheetTarget = null
            },
            onApplyPerSet = { updates, completeSetId ->
                viewModel.updateSetsAndOptionallyComplete(item.exercise, updates, completeSetId)
                weightRepsSheetTarget = null
            },
            onToggleSetCompleted = { set -> viewModel.toggleSet(item.exercise, set) },
            onToggleSetWarmup = { set -> viewModel.toggleSetWarmup(set) },
            onDeleteSet = { set -> viewModel.deleteSet(set) }
        )
    }

    cardioManualTarget?.let { (exName, set) ->
        CardioManualLogDialog(
            exerciseName = exName,
            set = set,
            onDismiss = { cardioManualTarget = null },
            onConfirm = { dur, inc, spd, hr, markDone ->
                viewModel.completeCardioManual(set.id, dur, inc, spd, hr, markDone)
                cardioManualTarget = null
            }
        )
    }
}

@Composable
private fun TodayTopBar(
    selectedDate: LocalDate,
    planTitle: String?,
    dayTitle: String,
    completedSets: Int,
    totalSets: Int,
    hasPlanDesc: Boolean,
    showLekeShortcuts: Boolean,
    onOpenLekeDoor: () -> Unit,
    onOpenLekeScan: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onJumpToday: () -> Unit,
    onOpenPlanDesc: () -> Unit
) {
    val colors = GymGoTheme.colors
    val today = remember { DateUtils.today() }
    val anchorMonday = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val initialPage = 1000
    val selectedWeekOffset = remember(selectedDate, anchorMonday) {
        val selMonday = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        ChronoUnit.WEEKS.between(anchorMonday, selMonday).toInt()
    }
    val pagerState = rememberPagerState(
        initialPage = (initialPage + selectedWeekOffset).coerceIn(0, 2000),
        pageCount = { 2001 }
    )

    LaunchedEffect(selectedWeekOffset) {
        val target = (initialPage + selectedWeekOffset).coerceIn(0, 2000)
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(target)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val pageOffset = pagerState.settledPage - initialPage
        if (pageOffset != selectedWeekOffset) {
            val newMonday = anchorMonday.plusWeeks(pageOffset.toLong())
            val newDate = newMonday.plusDays((selectedDate.dayOfWeek.value - 1).toLong())
            onSelectDate(newDate)
        }
    }

    val isNotToday = selectedDate != today
    val todayPillAlpha by animateFloatAsState(
        targetValue = if (isNotToday) 1f else 0f,
        label = "todayPillAlpha"
    )
    val monthLabel = "${selectedDate.year}年${selectedDate.monthValue}月"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 8.dp, start = 16.dp, end = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted,
                            fontWeight = FontWeight.Medium
                        )
                        Text(" · ", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                        Text(
                            text = planTitle ?: "无进行中计划",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (planTitle != null) colors.accentGreen else colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Spacer(Modifier.height(1.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = dayTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (totalSets > 0) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (completedSets == totalSets) colors.accentGreenContainer else colors.surfaceElevated
                            ) {
                                Text(
                                    text = "$completedSets/$totalSets 组",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (completedSets == totalSets) colors.accentGreen else colors.textSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .alpha(todayPillAlpha),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.accentBlueContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = isNotToday, onClick = onJumpToday)
                    ) {
                        Text(
                            text = "今天",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accentBlue,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                if (showLekeShortcuts) {
                    IconButton(onClick = onOpenLekeScan, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = ScanFrameIcon,
                            contentDescription = "乐刻扫一扫",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onOpenLekeDoor, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = "乐刻开门码",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (hasPlanDesc) {
                    IconButton(onClick = onOpenPlanDesc, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "计划说明与注意事项",
                            tint = colors.accentGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                pageSpacing = 8.dp
            ) { page ->
                val weekMonday = anchorMonday.plusWeeks((page - initialPage).toLong())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (offset in 0L..6L) {
                        val d = weekMonday.plusDays(offset)
                        val isSelected = d == selectedDate
                        val isToday = d == today
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isSelected -> colors.accentGreen
                                        isToday -> colors.surfaceElevated
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable { onSelectDate(d) }
                                .padding(vertical = 6.dp)
                        ) {
                            Text(
                                text = DateUtils.dayOfWeekShort(d.dayOfWeek.value),
                                fontSize = 11.sp,
                                color = if (isSelected) colors.onAccentGreen else colors.textMuted,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = d.dayOfMonth.toString(),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isSelected -> colors.onAccentGreen
                                    isToday -> colors.accentGreen
                                    else -> colors.textPrimary
                                }
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.outlineSubtle)
    }
}

@Composable
private fun EmptyDayCard(
    isRestDay: Boolean,
    isFuturePlanned: Boolean,
    hasActivePlan: Boolean,
    planDayTitle: String?,
    planDaySummary: String?,
    onStartPlannedNow: () -> Unit,
    onAddExercise: () -> Unit,
    onGoToPlans: () -> Unit
) {
    val colors = GymGoTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = when {
                    isFuturePlanned -> planDayTitle ?: "计划训练日"
                    isRestDay -> "今日休息恢复"
                    !hasActivePlan -> "还没有生效的训练计划"
                    else -> "今日暂无动作"
                },
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = when {
                    isFuturePlanned -> planDaySummary?.takeIf { it.isNotBlank() } ?: "未来训练日尚未开始，点击下方按钮可提前生成训练记录。"
                    isRestDay -> planDaySummary?.takeIf { it.isNotBlank() } ?: "好好睡眠与补充营养，如需临时加练可直接添加动作。"
                    !hasActivePlan -> "前往「计划」页导入 JSON 或一键加载示例计划，也可以直接开始自由训练。"
                    else -> "点击下方按钮添加力量或有氧动作。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            when {
                isFuturePlanned -> Button(
                    onClick = onStartPlannedNow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(42.dp)
                ) { Text("提前生成当日训练") }
                !hasActivePlan -> Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onGoToPlans,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(42.dp)
                    ) { Text("去导入计划") }
                    OutlinedButton(
                        onClick = onAddExercise,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        modifier = Modifier.height(42.dp)
                    ) { Text("自由训练", color = colors.textPrimary) }
                }
                else -> OutlinedButton(
                    onClick = onAddExercise,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.outlineSubtle),
                    modifier = Modifier.height(42.dp)
                ) { Text("临时加练", color = colors.textPrimary) }
            }
        }
    }
}

/**
 * Compact, gym-first strength card:
 * - Single-row header with draggable handle, name, muscle tag, overflow menu.
 * - Compact 3-cell metrics strip: [重量 × 次数 (tap to edit)] [RIR (read-only from plan)] [组休 ▶ (tap to start)].
 * - Horizontal FlowRow of square set buttons [1] [2] [3] [+]:
 *     • Tap = toggle completed + auto-start rest timer
 *     • Long press = single-set quick edit (weight, reps, custom rest, warmup, delete)
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun StrengthExerciseCard(
    item: LoggedExerciseWithSets,
    defaultRestSeconds: Int,
    lastSessionSummary: String?,
    isDragging: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    dragHandleModifier: Modifier,
    modifier: Modifier = Modifier,
    onClickExerciseWeight: () -> Unit,
    onToggleSet: (LoggedSetEntity) -> Unit,
    onLongPressSet: (LoggedSetEntity) -> Unit,
    onAddSet: () -> Unit,
    onStartRest: () -> Unit,
    onEdit: () -> Unit,
    onSwap: () -> Unit,
    onInsertBelow: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = GymGoTheme.colors
    val ex = item.exercise
    val sets = item.sortedSets
    val workingSets = sets.filter { !it.isWarmup }
    val completedWorking = workingSets.count { it.completed }
    val allDone = workingSets.isNotEmpty() && completedWorking == workingSets.size
    var menuExpanded by remember { mutableStateOf(false) }
    var cueExpanded by remember { mutableStateOf(false) }

    // Check if working sets share one weight or have per-set differences (drop sets / pyramid / top-set)
    val distinctWeights = workingSets.mapNotNull { it.weightKg }.distinct()
    val hasMixedWeights = distinctWeights.size > 1
    val primaryWeight = distinctWeights.firstOrNull()
    val weightSummaryText = when {
        distinctWeights.isEmpty() -> "设重量"
        !hasMixedWeights -> "${DateUtils.formatWeight(distinctWeights.first())} kg"
        else -> "${DateUtils.formatWeight(workingSets.firstNotNullOf { it.weightKg })}→${DateUtils.formatWeight(workingSets.last { it.weightKg != null }.weightKg!!)} kg"
    }
    val nextSet = workingSets.firstOrNull { !it.completed }
    val resolvedRest = DateUtils.resolveRestSeconds(nextSet?.restSeconds, ex.restSeconds, defaultRestSeconds)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDragging) colors.surfaceHighest else colors.surface,
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = when {
                isDragging -> colors.accentGreen
                allDone -> colors.accentGreen.copy(alpha = 0.5f)
                else -> colors.outlineSubtle
            }
        ),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            // Row 1: Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = dragHandleModifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "拖动排序",
                        tint = colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = ex.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (ex.targetMuscle.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        SmallBadge(ex.targetMuscle, colors.surfaceElevated, colors.textSecondary)
                    }
                    if (ex.isSwapped) {
                        Spacer(Modifier.width(4.dp))
                        SmallBadge("换", colors.accentAmberContainer, colors.accentAmber)
                    }
                    if (ex.planExerciseId == null) {
                        Spacer(Modifier.width(4.dp))
                        SmallBadge("加", colors.accentBlueContainer, colors.accentBlue)
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 8.dp,
                        containerColor = colors.surface
                    ) {
                        DropdownMenuItem(
                            text = { Text("编辑动作参数") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { menuExpanded = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text("一键换替补动作") },
                            leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null) },
                            onClick = { menuExpanded = false; onSwap() }
                        )
                        DropdownMenuItem(
                            text = { Text("在下方插入动作") },
                            leadingIcon = { Icon(Icons.Rounded.Add, null) },
                            onClick = { menuExpanded = false; onInsertBelow() }
                        )
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = { Text("上移") },
                                leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                                onClick = { menuExpanded = false; onMoveUp() }
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = { Text("下移") },
                                leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                onClick = { menuExpanded = false; onMoveDown() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("删除动作", color = colors.dangerRed) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = colors.dangerRed) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Row 2: Compact 3-cell metrics strip (equal height & aligned baselines)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Weight × Reps (clickable to open unified uniform/per-set bottom sheet)
                val distinctReps = workingSets.mapNotNull { it.reps }.distinct()
                val defaultParsedReps = DateUtils.parseDefaultReps(ex.repRange)
                val repText = when {
                    distinctReps.size == 1 && distinctReps.first() != defaultParsedReps -> distinctReps.first().toString()
                    else -> ex.repRange.ifBlank { distinctReps.firstOrNull()?.toString() ?: "-" }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceElevated,
                    modifier = Modifier
                        .weight(1.45f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onClickExerciseWeight)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (hasMixedWeights) "分重量 × 次数" else "重量 × 次数",
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            color = colors.textMuted,
                            maxLines = 1
                        )
                        Text(
                            text = "$weightSummaryText × $repText",
                            style = MaterialTheme.typography.titleSmall,
                            lineHeight = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (primaryWeight != null) colors.textPrimary else colors.accentBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // RIR (strictly read-only from plan)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceElevated,
                    modifier = Modifier
                        .weight(0.6f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "RIR",
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            color = colors.textMuted,
                            maxLines = 1
                        )
                        Text(
                            text = ex.targetRir.ifBlank { "-" },
                            style = MaterialTheme.typography.titleSmall,
                            lineHeight = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }

                // Rest timer button (clickable, uses 3-tier priority)
                val restLabel = if (resolvedRest >= 60) DateUtils.formatDurationMmSs(resolvedRest) else "${resolvedRest}s"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accentGreenContainer.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, colors.accentGreen.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onStartRest)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "组休",
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            color = colors.textMuted,
                            maxLines = 1
                        )
                        Text(
                            text = "$restLabel ▶",
                            style = MaterialTheme.typography.titleSmall,
                            lineHeight = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.accentGreen,
                            maxLines = 1
                        )
                    }
                }
            }

            // Optional 1-line last session reference
            if (!lastSessionSummary.isNullOrBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = lastSessionSummary,
                    fontSize = 11.sp,
                    color = colors.accentBlue,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Compact cue (tap to expand if > 2 lines)
            if (ex.cue.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = ex.cue,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = if (cueExpanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { cueExpanded = !cueExpanded }
                )
            }

            Spacer(Modifier.height(8.dp))

            // Row 3: Horizontal square set-check strip + compact [+] button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$completedWorking/${workingSets.size}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = if (allDone) colors.accentGreen else colors.textMuted,
                    modifier = Modifier.padding(end = 8.dp)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    sets.forEach { set ->
                        val hasCustomRest = (set.restSeconds ?: 0) > 0 && !set.isWarmup
                        val showWeightInSquare = set.weightKg != null && (hasMixedWeights || set.isWarmup)
                        val subTag = when {
                            showWeightInSquare -> DateUtils.formatWeight(set.weightKg!!)
                            hasCustomRest -> "${set.restSeconds}s"
                            else -> null
                        }
                        val bg = when {
                            set.completed -> colors.accentGreen
                            set.isWarmup -> colors.accentAmberContainer
                            else -> colors.surfaceElevated
                        }
                        val fg = when {
                            set.completed -> colors.onAccentGreen
                            set.isWarmup -> colors.accentAmber
                            else -> colors.textPrimary
                        }
                        val border = when {
                            set.completed -> colors.accentGreen
                            set.isWarmup -> colors.accentAmber.copy(alpha = 0.5f)
                            subTag != null -> colors.accentBlue.copy(alpha = 0.65f)
                            else -> colors.outlineStrong.copy(alpha = 0.6f)
                        }

                        Box(
                            modifier = Modifier
                                .size(width = if (subTag != null) 46.dp else 40.dp, height = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg)
                                .combinedClickable(
                                    onClick = { onToggleSet(set) },
                                    onLongClick = { onLongPressSet(set) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, border),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    if (set.completed) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已完成",
                                            tint = fg,
                                            modifier = Modifier.size(if (subTag != null) 16.dp else 19.dp)
                                        )
                                    } else {
                                        Text(
                                            text = if (set.isWarmup) "W" else set.setIndex.toString(),
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = fg,
                                            lineHeight = 14.sp
                                        )
                                    }
                                    if (subTag != null) {
                                        Text(
                                            text = subTag,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 9.sp,
                                            lineHeight = 10.sp,
                                            color = if (set.completed) fg.copy(alpha = 0.85f) else colors.accentBlue,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Compact [+] square inline with sets (replaces giant full-width button)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onAddSet),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, colors.outlineStrong.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "加一组",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardioExerciseCard(
    item: LoggedExerciseWithSets,
    isDragging: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    dragHandleModifier: Modifier,
    modifier: Modifier = Modifier,
    onStartCountdown: (LoggedSetEntity, Int) -> Unit,
    onManualLog: (LoggedSetEntity) -> Unit,
    onEdit: () -> Unit,
    onInsertBelow: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = GymGoTheme.colors
    val ex = item.exercise
    val preset = remember(ex.cardioPresetJson) { decodeCardioPreset(ex.cardioPresetJson) }
    val set = item.sortedSets.firstOrNull()
    var menuExpanded by remember { mutableStateOf(false) }

    val durationSec = set?.durationSec ?: preset?.durationSec ?: 1200
    val incline = set?.inclinePct ?: preset?.inclinePct
    val speed = set?.speedKmh ?: preset?.speedKmh
    val avgHr = set?.avgHr
    val completed = set?.completed == true

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDragging) colors.surfaceHighest else colors.surface,
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = when {
                isDragging -> colors.accentBlue
                completed -> colors.accentBlue.copy(alpha = 0.55f)
                else -> colors.outlineSubtle
            }
        ),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = dragHandleModifier.size(28.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "拖动排序",
                        tint = colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(colors.accentBlueContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.DirectionsRun, contentDescription = null, tint = colors.accentBlue, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(ex.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(6.dp))
                    SmallBadge(
                        text = if (completed) "已完成" else "有氧",
                        bg = colors.accentBlueContainer,
                        fg = colors.accentBlue
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 8.dp,
                        containerColor = colors.surface
                    ) {
                        DropdownMenuItem(
                            text = { Text("编辑动作") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { menuExpanded = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text("在下方插入动作") },
                            leadingIcon = { Icon(Icons.Rounded.Add, null) },
                            onClick = { menuExpanded = false; onInsertBelow() }
                        )
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = { Text("上移") },
                                leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                                onClick = { menuExpanded = false; onMoveUp() }
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = { Text("下移") },
                                leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                onClick = { menuExpanded = false; onMoveDown() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("删除动作", color = colors.dangerRed) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = colors.dangerRed) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            val summaryParts = buildList {
                add(DateUtils.formatDurationReadable(durationSec))
                incline?.let { add("坡度 ${DateUtils.formatNumber(it)}%") }
                speed?.let { add("${DateUtils.formatNumber(it)} km/h") }
                avgHr?.let { add("${it} bpm") }
            }.joinToString(" · ")

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.surfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(
                        enabled = set != null,
                        onClick = { set?.let(onManualLog) },
                        onLongClick = { set?.let(onManualLog) }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = summaryParts,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text("改参数", fontSize = 11.sp, color = colors.accentBlue)
                }
            }
            preset?.targetHrHint?.takeIf { it.isNotBlank() && avgHr == null }?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            }
            if (ex.cue.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(ex.cue, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            if (set != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Use matching Surface containers for both buttons so combinedClickable + fixed height
                    // stay pixel-aligned without Material 3 minimumInteractiveComponentSize mismatch.
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentBlue,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(
                                onClick = { onStartCountdown(set, durationSec) },
                                onLongClick = { onManualLog(set) }
                            )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.onAccentBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("倒计时", color = colors.onAccentBlue, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, colors.outlineStrong),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onManualLog(set) }
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (completed) "修改数据" else "录入完成",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallBadge(text: String, bg: Color, fg: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

/** Hollow 4-corner viewfinder frame with a single horizontal scan line in the center. */
private val ScanFrameIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ScanFrame",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        val stroke = SolidColor(Color.Black)
        // Top-left corner
        path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(4f, 8.5f)
            verticalLineTo(6.5f)
            quadTo(4f, 4f, 6.5f, 4f)
            horizontalLineTo(8.5f)
        }
        // Top-right corner
        path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(15.5f, 4f)
            horizontalLineTo(17.5f)
            quadTo(20f, 4f, 20f, 6.5f)
            verticalLineTo(8.5f)
        }
        // Bottom-left corner
        path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(4f, 15.5f)
            verticalLineTo(17.5f)
            quadTo(4f, 20f, 6.5f, 20f)
            horizontalLineTo(8.5f)
        }
        // Bottom-right corner
        path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(15.5f, 20f)
            horizontalLineTo(17.5f)
            quadTo(20f, 20f, 20f, 17.5f)
            verticalLineTo(15.5f)
        }
        // Center horizontal scan line
        path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round) {
            moveTo(4.5f, 12f)
            horizontalLineTo(19.5f)
        }
    }.build()
}
