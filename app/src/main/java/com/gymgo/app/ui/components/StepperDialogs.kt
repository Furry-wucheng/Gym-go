package com.gymgo.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymgo.app.data.db.LoggedSetEntity
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.ui.theme.GymGoTheme
import kotlin.math.roundToInt

/**
 * Modern Material 3 ModalBottomSheet for editing an exercise's weights & reps.
 * Supports BOTH uniform editing ("全部未完成") AND per-set independent editing ("第1组 / 第2组 / ...")
 * in a single sheet — ideal for both straight sets and pyramid/drop sets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseWeightRepsSheet(
    exerciseName: String,
    repRangeHint: String,
    sets: List<LoggedSetEntity>,
    exerciseRestSeconds: Int,
    defaultRestSeconds: Int,
    initialSelectedSetId: Long? = null, // null = "全部未完成"
    onDismiss: () -> Unit,
    onApplyUniform: (weightKg: Double?, includeCompleted: Boolean) -> Unit,
    onApplyPerSet: (updates: List<Pair<Long, Pair<Double?, Int?>>>) -> Unit,
    onEditSetRest: (LoggedSetEntity) -> Unit,
    onToggleSetWarmup: (LoggedSetEntity) -> Unit,
    onDeleteSet: (LoggedSetEntity) -> Unit
) {
    val colors = GymGoTheme.colors
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val workingSets = remember(sets) { sets.filter { !it.isWarmup } }
    val allOrdered = remember(sets) { sets.sortedBy { it.setIndex } }

    // Draft map of setId -> (weightKg, reps)
    val weightDrafts = remember(sets) {
        mutableStateMapOf<Long, Double?>().apply {
            sets.forEach { put(it.id, it.weightKg) }
        }
    }
    val repsDrafts = remember(sets) {
        mutableStateMapOf<Long, Int?>().apply {
            sets.forEach { put(it.id, it.reps) }
        }
    }

    // null means "全部未完成" (uniform mode)
    var selectedSetId by remember(initialSelectedSetId) { mutableStateOf(initialSelectedSetId) }
    var includeCompleted by remember { mutableStateOf(workingSets.none { !it.completed }) }
    var showKeyboard by remember { mutableStateOf(false) }

    val activeSet = allOrdered.firstOrNull { it.id == selectedSetId }
    val currentWeight: Double = if (activeSet != null) {
        weightDrafts[activeSet.id] ?: 0.0
    } else {
        workingSets.firstOrNull { !it.completed && weightDrafts[it.id] != null }?.let { weightDrafts[it.id] }
            ?: workingSets.firstOrNull { weightDrafts[it.id] != null }?.let { weightDrafts[it.id] }
            ?: 0.0
    }
    val currentWeightIsNull: Boolean = if (activeSet != null) {
        weightDrafts[activeSet.id] == null
    } else {
        workingSets.all { weightDrafts[it.id] == null }
    }
    val currentReps: Int = activeSet?.let { repsDrafts[it.id] }
        ?: DateUtils.parseDefaultReps(repRangeHint)
        ?: 10

    var uniformWeight by remember(sets) {
        mutableStateOf(
            workingSets.firstOrNull { !it.completed && it.weightKg != null }?.weightKg
                ?: workingSets.firstOrNull { it.weightKg != null }?.weightKg
        )
    }
    var hasPerSetEdits by remember { mutableStateOf(false) }
    var textInput by remember(selectedSetId, showKeyboard) {
        val w = if (activeSet != null) weightDrafts[activeSet.id] else uniformWeight
        mutableStateOf(w?.let { DateUtils.formatWeight(it) }.orEmpty())
    }

    fun setWeight(newWeight: Double?) {
        val clamped = newWeight?.let { (it * 10.0).roundToInt() / 10.0 }?.coerceIn(0.0, 600.0)
        if (activeSet != null) {
            weightDrafts[activeSet.id] = clamped
            hasPerSetEdits = true
        } else {
            uniformWeight = clamped
            // Also reflect in drafts so switching to a set tab shows the updated baseline
            val targets = if (includeCompleted || workingSets.none { !it.completed }) workingSets else workingSets.filter { !it.completed }
            targets.forEach { weightDrafts[it.id] = clamped }
        }
        textInput = clamped?.let { DateUtils.formatWeight(it) }.orEmpty()
    }

    fun adjustWeight(delta: Double) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val base = if (activeSet != null) (weightDrafts[activeSet.id] ?: 0.0) else (uniformWeight ?: 0.0)
        setWeight((base + delta).coerceAtLeast(0.0))
    }

    fun adjustReps(delta: Int) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (activeSet != null) {
            val next = ((repsDrafts[activeSet.id] ?: currentReps) + delta).coerceIn(1, 200)
            repsDrafts[activeSet.id] = next
            hasPerSetEdits = true
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(exerciseName, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    if (repRangeHint.isNotBlank()) {
                        Text("计划参考次数：$repRangeHint", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    }
                }
                IconButton(
                    onClick = { showKeyboard = !showKeyboard },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                ) {
                    Icon(
                        imageVector = if (showKeyboard) Icons.Rounded.Tune else Icons.Rounded.Keyboard,
                        contentDescription = if (showKeyboard) "步进模式" else "键盘输入",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Target selector pills: "全部未完成" | "#1 · 25" | "#2 · 22.5" | ...
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TonalPill(
                    text = if (workingSets.none { !it.completed }) "全部组" else "全部未完成",
                    selected = selectedSetId == null,
                    onClick = { selectedSetId = null }
                )
                allOrdered.forEach { s ->
                    val tag = if (s.isWarmup) "W" else "第${s.setIndex}组"
                    val wStr = weightDrafts[s.id]?.let { " · ${DateUtils.formatWeight(it)}" } ?: ""
                    TonalPill(
                        text = "$tag$wStr",
                        selected = selectedSetId == s.id,
                        leadingCheck = s.completed,
                        accentColor = if (s.isWarmup) colors.accentAmber else colors.accentGreen,
                        onClick = { selectedSetId = s.id }
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Weight display / input
            if (showKeyboard) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { raw ->
                        textInput = raw
                        val parsed = raw.toDoubleOrNull()
                        if (raw.isBlank()) setWeight(null)
                        else if (parsed != null) setWeight(parsed)
                    },
                    label = { Text("重量 (kg)，留空表示未设") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentGreen,
                        unfocusedBorderColor = colors.outlineSubtle,
                        focusedContainerColor = colors.surfaceElevated,
                        unfocusedContainerColor = colors.surfaceElevated
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val displayWeight = if (activeSet != null) weightDrafts[activeSet.id] else uniformWeight
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceElevated)
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = displayWeight?.let { DateUtils.formatWeight(it) } ?: if (currentWeightIsNull) "--" else DateUtils.formatWeight(currentWeight),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 44.sp,
                            color = colors.textPrimary,
                            lineHeight = 44.sp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "kg",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textMuted,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Modern rounded tonal step buttons
                TonalStepRow(
                    steps = listOf(-5.0, -2.5, +2.5, +5.0),
                    formatter = { if (it > 0) "+${DateUtils.formatNumber(it)}" else DateUtils.formatNumber(it) },
                    highlightPositive = true,
                    onStep = ::adjustWeight
                )
                Spacer(Modifier.height(8.dp))
                TonalStepRow(
                    steps = listOf(-1.0, -0.5, +0.5, +1.0),
                    formatter = { if (it > 0) "+${DateUtils.formatNumber(it)}" else DateUtils.formatNumber(it) },
                    highlightPositive = false,
                    onStep = ::adjustWeight
                )
            }

            // Per-set reps counter when a single set is selected
            if (activeSet != null) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("本组次数", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                        if (repRangeHint.isNotBlank()) {
                            Text("目标 $repRangeHint", fontSize = 11.sp, color = colors.textMuted)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircleStepIcon(Icons.Rounded.Remove, "减1次") { adjustReps(-1) }
                        Text(
                            text = "${repsDrafts[activeSet.id] ?: currentReps}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = colors.textPrimary,
                            modifier = Modifier.width(36.dp),
                            textAlign = TextAlign.Center
                        )
                        CircleStepIcon(Icons.Rounded.Add, "加1次", accent = true) { adjustReps(1) }
                    }
                }

                // Quick "同步到后续未完成组" pill when editing a single set that has following uncompleted sets
                val following = allOrdered.filter { it.setIndex > activeSet.setIndex && !it.completed }
                if (following.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            val w = weightDrafts[activeSet.id]
                            following.forEach { weightDrafts[it.id] = w }
                            hasPerSetEdits = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("将该重量同步到后续 ${following.size} 个未完成组", color = colors.accentBlue, style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Inline per-set quick actions (merged from SingleSetQuickEditDialog — no extra jump!)
                Spacer(Modifier.height(8.dp))
                val resolvedRest = DateUtils.resolveRestSeconds(activeSet.restSeconds, exerciseRestSeconds, defaultRestSeconds)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TonalPill(
                        text = if ((activeSet.restSeconds ?: 0) > 0) "组休 ${activeSet.restSeconds}s" else "组休 ${resolvedRest}s",
                        selected = (activeSet.restSeconds ?: 0) > 0,
                        accentColor = colors.accentBlue,
                        onClick = { onDismiss(); onEditSetRest(activeSet) }
                    )
                    TonalPill(
                        text = if (activeSet.isWarmup) "改正式组" else "标热身 W",
                        selected = activeSet.isWarmup,
                        accentColor = colors.accentAmber,
                        onClick = { onToggleSetWarmup(activeSet); onDismiss() }
                    )
                    if (allOrdered.size > 1) {
                        TonalPill(
                            text = "删除该组",
                            selected = true,
                            accentColor = colors.dangerRedContainer,
                            textColorOverride = colors.dangerRed,
                            onClick = { onDeleteSet(activeSet); onDismiss() }
                        )
                    }
                }
            } else if (workingSets.any { it.completed } && workingSets.any { !it.completed }) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TonalPill(
                        text = "同时覆盖已完成组",
                        selected = includeCompleted,
                        leadingCheck = includeCompleted,
                        accentColor = colors.accentBlue,
                        onClick = { includeCompleted = !includeCompleted }
                    )
                    TextButton(onClick = { setWeight(null) }) {
                        Text("清空", color = colors.textMuted)
                    }
                }
            } else {
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = { setWeight(null) },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("清空重量", color = colors.textMuted)
                }
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    if (hasPerSetEdits || selectedSetId != null) {
                        val updates = allOrdered.mapNotNull { s ->
                            val nw = weightDrafts[s.id]
                            val nr = repsDrafts[s.id]
                            if (nw != s.weightKg || nr != s.reps) {
                                s.id to (nw to nr)
                            } else null
                        }
                        if (updates.isNotEmpty()) {
                            onApplyPerSet(updates)
                        } else {
                            onDismiss()
                        }
                    } else {
                        onApplyUniform(uniformWeight, includeCompleted)
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentGreen,
                    contentColor = colors.onAccentGreen
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("保存", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Modern Material 3 ModalBottomSheet with tonal presets + smooth Slider for per-set rest seconds.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RestSecondsPickerSheet(
    initialSeconds: Int?,
    fallbackSeconds: Int,
    fallbackLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (Int?) -> Unit
) {
    val colors = GymGoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presets = listOf(45, 60, 90, 120, 150, 180, 240, 300)
    var useFallback by remember { mutableStateOf(initialSeconds == null || initialSeconds <= 0) }
    var sliderSeconds by remember {
        mutableDoubleStateOf((initialSeconds?.takeIf { it > 0 } ?: fallbackSeconds).coerceIn(15, 360).toDouble())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text("本组组间休息", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Text("${fallbackLabel}为 ${DateUtils.formatDurationReadable(fallbackSeconds)}", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surfaceElevated)
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (useFallback) fallbackLabel else DateUtils.formatDurationMmSs(sliderSeconds.roundToInt()),
                    fontFamily = if (useFallback) FontFamily.SansSerif else FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (useFallback) 24.sp else 38.sp,
                    color = if (useFallback) colors.accentBlue else colors.textPrimary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TonalPill(
                    text = fallbackLabel,
                    selected = useFallback,
                    accentColor = colors.accentBlue,
                    onClick = { useFallback = true }
                )
                presets.forEach { sec ->
                    val label = if (sec >= 60 && sec % 60 == 0) "${sec / 60}分" else "${sec}s"
                    TonalPill(
                        text = label,
                        selected = !useFallback && sliderSeconds.roundToInt() == sec,
                        onClick = {
                            useFallback = false
                            sliderSeconds = sec.toDouble()
                        }
                    )
                }
            }

            Column {
                Slider(
                    value = sliderSeconds.toFloat(),
                    onValueChange = {
                        useFallback = false
                        sliderSeconds = ((it / 15f).roundToInt() * 15).coerceIn(15, 360).toDouble()
                    },
                    valueRange = 15f..360f,
                    steps = 22,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accentGreen,
                        activeTrackColor = colors.accentGreen,
                        inactiveTrackColor = colors.surfaceHighest
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("15秒", fontSize = 11.sp, color = colors.textMuted)
                    Text("3分钟", fontSize = 11.sp, color = colors.textMuted)
                    Text("6分钟", fontSize = 11.sp, color = colors.textMuted)
                }
            }

            Button(
                onClick = { onConfirm(if (useFallback) null else sliderSeconds.roundToInt()) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentGreen,
                    contentColor = colors.onAccentGreen
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("确定", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun TonalPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingCheck: Boolean = false,
    accentColor: androidx.compose.ui.graphics.Color? = null,
    textColorOverride: androidx.compose.ui.graphics.Color? = null
) {
    val colors = GymGoTheme.colors
    val accent = accentColor ?: colors.accentGreen
    val bg = if (selected) accent else colors.surfaceElevated
    val fg = textColorOverride ?: if (selected) {
        if (accent == colors.accentGreen) colors.onAccentGreen
        else if (accent == colors.accentBlue) colors.onAccentBlue
        else colors.bg
    } else colors.textPrimary

    Surface(
        shape = CircleShape,
        color = bg,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingCheck) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}

@Composable
private fun CircleStepIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    val colors = GymGoTheme.colors
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (accent) colors.accentGreenContainer else colors.surfaceHighest)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (accent) colors.accentGreen else colors.textPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun <T : Number> TonalStepRow(
    steps: List<T>,
    formatter: (T) -> String,
    highlightPositive: Boolean,
    onStep: (T) -> Unit
) {
    val colors = GymGoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        steps.forEach { step ->
            val isPos = step.toDouble() > 0.0
            val bg = if (highlightPositive && isPos) colors.accentGreenContainer else colors.surfaceElevated
            val fg = if (highlightPositive && isPos) colors.accentGreen else colors.textPrimary
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .clickable { onStep(step) }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = formatter(step),
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}
