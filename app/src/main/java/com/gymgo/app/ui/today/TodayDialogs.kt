package com.gymgo.app.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymgo.app.data.db.LoggedExerciseEntity
import com.gymgo.app.data.db.LoggedSetEntity
import com.gymgo.app.data.model.AlternativeExercise
import com.gymgo.app.data.model.CardioPreset
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.data.repo.NewExerciseInput
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.domain.ExerciseLibrary
import com.gymgo.app.domain.LibraryExercise
import com.gymgo.app.domain.MuscleGroup
import com.gymgo.app.ui.components.GymGoChip
import com.gymgo.app.ui.theme.GymGoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanDescDialog(
    title: String,
    dateRange: String,
    desc: String,
    onDismiss: () -> Unit
) {
    val colors = GymGoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(bottom = 24.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            Text(dateRange, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = desc.ifBlank { "当前计划未填写说明或注意事项。" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) { Text("知道了") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExerciseDialog(
    defaultRestSeconds: Int,
    historyNames: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (NewExerciseInput) -> Unit
) {
    val colors = GymGoTheme.colors
    var type by remember { mutableStateOf(ExerciseType.STRENGTH) }
    var filterMuscle by remember { mutableStateOf<MuscleGroup?>(null) }
    var name by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf("") }
    var setsText by remember { mutableStateOf("3") }
    var repRange by remember { mutableStateOf("8-12") }
    var targetRir by remember { mutableStateOf("2") }
    var weightText by remember { mutableStateOf("") }
    var restText by remember { mutableStateOf("") }
    var cue by remember { mutableStateOf("") }

    var durationMinText by remember { mutableStateOf("20") }
    var inclineText by remember { mutableStateOf("") }
    var speedText by remember { mutableStateOf("") }
    var hrHint by remember { mutableStateOf("") }

    val libraryMatches = remember(name, type, filterMuscle) {
        ExerciseLibrary.search(
            query = name,
            type = type,
            muscle = if (type == ExerciseType.STRENGTH) filterMuscle else null,
            limit = 15
        )
    }
    val historyMatches = remember(name, historyNames, libraryMatches) {
        val libNames = libraryMatches.map { it.name.lowercase() }.toSet()
        val q = name.trim()
        historyNames
            .filter { it.lowercase() !in libNames }
            .filter { q.isEmpty() || ExerciseLibrary.fuzzyScore(q, listOf(it)) > 0 }
            .take(5)
    }
    val showSuggestions = remember(name, filterMuscle, libraryMatches, historyMatches) {
        val exactLib = ExerciseLibrary.findByName(name)?.name.equals(name.trim(), ignoreCase = true)
        !exactLib && (libraryMatches.isNotEmpty() || historyMatches.isNotEmpty())
    }

    fun applyLibrary(ex: LibraryExercise) {
        name = ex.name
        muscle = ex.primary.label
        repRange = ex.defaultRepRange
        restText = ex.defaultRestSeconds.toString()
        cue = ex.cue
        ex.cardioPreset?.let { cp ->
            durationMinText = (cp.durationSec / 60).coerceAtLeast(1).toString()
            inclineText = cp.inclinePct?.let { DateUtils.formatNumber(it) } ?: ""
            speedText = cp.speedKmh?.let { DateUtils.formatNumber(it) } ?: ""
            hrHint = cp.targetHrHint
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("添加动作（仅本次训练）", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GymGoChip(
                        text = "力量训练",
                        selected = type == ExerciseType.STRENGTH,
                        onClick = { type = ExerciseType.STRENGTH }
                    )
                    GymGoChip(
                        text = "有氧训练",
                        selected = type == ExerciseType.CARDIO,
                        onClick = { type = ExerciseType.CARDIO; filterMuscle = null },
                        accentColor = colors.accentBlue
                    )
                }

                if (type == ExerciseType.STRENGTH) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GymGoChip(
                            text = "全部",
                            selected = filterMuscle == null,
                            onClick = { filterMuscle = null }
                        )
                        MuscleGroup.strengthGroups.forEach { mg ->
                            GymGoChip(
                                text = mg.label,
                                selected = filterMuscle == mg,
                                onClick = { filterMuscle = if (filterMuscle == mg) null else mg }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("搜索动作库或输入自定义名称 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showSuggestions) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            historyMatches.forEach { hName ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            name = hName
                                            ExerciseLibrary.findByName(hName)?.let(::applyLibrary)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(hName, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                    Text("历史", style = MaterialTheme.typography.labelSmall, color = colors.accentBlue)
                                }
                            }
                            libraryMatches.forEach { ex ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { applyLibrary(ex) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(ex.name, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                                    Text(ex.primary.label, style = MaterialTheme.typography.labelSmall, color = colors.accentGreen)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = muscle,
                    onValueChange = { muscle = it },
                    label = { Text("目标肌群（如 胸/背阔/肩中束/股四）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == ExerciseType.STRENGTH) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = setsText,
                            onValueChange = { setsText = it.filter(Char::isDigit) },
                            label = { Text("组数") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = repRange,
                            onValueChange = { repRange = it },
                            label = { Text("目标次数") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = { Text("参考重量 kg") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = restText,
                            onValueChange = { restText = it.filter(Char::isDigit) },
                            label = { Text("组休(秒,空=默认${defaultRestSeconds}s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = targetRir,
                        onValueChange = { targetRir = it },
                        label = { Text("目标 RIR") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = durationMinText,
                            onValueChange = { durationMinText = it.filter(Char::isDigit) },
                            label = { Text("时长(分钟)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = inclineText,
                            onValueChange = { inclineText = it },
                            label = { Text("坡度 %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = speedText,
                            onValueChange = { speedText = it },
                            label = { Text("速度 km/h") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = hrHint,
                            onValueChange = { hrHint = it },
                            label = { Text("心率提示") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = cue,
                    onValueChange = { cue = it },
                    label = { Text("动作要点 (cue)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            Spacer(Modifier.height(4.dp))
            Button(
                enabled = name.isNotBlank(),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                onClick = {
                    val preset = if (type == ExerciseType.CARDIO) {
                        CardioPreset(
                            durationSec = (durationMinText.toIntOrNull() ?: 20).coerceAtLeast(1) * 60,
                            inclinePct = inclineText.toDoubleOrNull(),
                            speedKmh = speedText.toDoubleOrNull(),
                            targetHrHint = hrHint.trim()
                        )
                    } else null
                    onConfirm(
                        NewExerciseInput(
                            name = name.trim(),
                            type = type,
                            targetMuscle = muscle.trim(),
                            targetSets = setsText.toIntOrNull() ?: 3,
                            repRange = repRange.ifBlank { "8-12" },
                            targetRir = targetRir.trim(),
                            defaultWeightKg = weightText.toDoubleOrNull(),
                            restSeconds = restText.toIntOrNull()?.takeIf { it > 0 } ?: 0,
                            cue = cue.trim(),
                            cardioPreset = preset
                        )
                    )
                }
            ) { Text("添加动作") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditExerciseDialog(
    exercise: LoggedExerciseEntity,
    onDismiss: () -> Unit,
    onConfirm: (name: String, muscle: String, repRange: String, targetRir: String, restSeconds: Int, cue: String) -> Unit
) {
    val colors = GymGoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(exercise.name) }
    var muscle by remember { mutableStateOf(exercise.targetMuscle) }
    var repRange by remember { mutableStateOf(exercise.repRange) }
    var targetRir by remember { mutableStateOf(exercise.targetRir) }
    var restText by remember { mutableStateOf(exercise.restSeconds.takeIf { it > 0 }?.toString().orEmpty()) }
    var cue by remember { mutableStateOf(exercise.cue) }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("编辑动作（不影响原计划）", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("动作名称") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = muscle,
                onValueChange = { muscle = it },
                label = { Text("目标肌群") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (exercise.type == ExerciseType.STRENGTH.name) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = repRange,
                        onValueChange = { repRange = it },
                        label = { Text("目标次数") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetRir,
                        onValueChange = { targetRir = it },
                        label = { Text("目标 RIR") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = restText,
                    onValueChange = { restText = it.filter(Char::isDigit) },
                    label = { Text("组间休息(秒，留空使用设置页默认兜底)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = cue,
                onValueChange = { cue = it },
                label = { Text("动作要点 (cue)") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            Button(
                enabled = name.isNotBlank(),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                onClick = {
                    onConfirm(
                        name.trim(),
                        muscle.trim(),
                        repRange.trim(),
                        targetRir.trim(),
                        restText.toIntOrNull()?.takeIf { it > 0 } ?: 0,
                        cue.trim()
                    )
                }
            ) { Text("保存修改") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwapAlternativeDialog(
    currentName: String,
    currentMuscle: String,
    alternatives: List<AlternativeExercise>,
    onDismiss: () -> Unit,
    onSelect: (AlternativeExercise) -> Unit
) {
    val colors = GymGoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val mergedAlts = remember(currentName, alternatives) {
        val existingNames = alternatives.map { it.name.lowercase() }.toSet()
        alternatives + ExerciseLibrary.alternativesFor(currentName).filter { it.name.lowercase() !in existingNames }
    }
    val primaryGroup = remember(currentName, currentMuscle) {
        ExerciseLibrary.resolveMuscles(currentName, currentMuscle).first
    }
    val searchResults = remember(query, primaryGroup, currentName) {
        ExerciseLibrary.search(
            query = query,
            type = ExerciseType.STRENGTH,
            muscle = if (query.isBlank()) primaryGroup else null,
            limit = 15
        ).filter { !it.name.equals(currentName, ignoreCase = true) }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("替换：$currentName", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜索动作库或输入自定义名称") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (mergedAlts.isNotEmpty() && query.isBlank()) {
                Text("推荐替补动作", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                mergedAlts.forEach { alt ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(alt) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(alt.name, style = MaterialTheme.typography.titleSmall, color = colors.accentGreen)
                            if (alt.cue.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(alt.cue, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                            }
                        }
                    }
                }
            }
            if (searchResults.isNotEmpty()) {
                Text(
                    text = if (query.isBlank()) "同肌群（${primaryGroup.label}）动作" else "搜索结果",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        searchResults.forEach { ex ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelect(
                                            AlternativeExercise(
                                                name = ex.name,
                                                targetMuscle = ex.primary.label,
                                                repRange = ex.defaultRepRange,
                                                cue = ex.cue
                                            )
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(ex.name, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                Text(ex.primary.label, style = MaterialTheme.typography.labelMedium, color = colors.accentBlue)
                            }
                        }
                    }
                }
            }
            if (query.isNotBlank()) {
                Button(
                    onClick = { onSelect(AlternativeExercise(name = query.trim())) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) { Text("替换为「${query.trim()}」") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardioManualLogDialog(
    exerciseName: String,
    set: LoggedSetEntity,
    onDismiss: () -> Unit,
    onConfirm: (durationSec: Int, inclinePct: Double?, speedKmh: Double?, avgHr: Int?, markCompleted: Boolean) -> Unit
) {
    val colors = GymGoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initSec = set.durationSec ?: 1200
    var minText by remember { mutableStateOf((initSec / 60).toString()) }
    var secText by remember { mutableStateOf((initSec % 60).toString()) }
    var inclineText by remember { mutableStateOf(set.inclinePct?.let { DateUtils.formatNumber(it) } ?: "") }
    var speedText by remember { mutableStateOf(set.speedKmh?.let { DateUtils.formatNumber(it) } ?: "") }
    var hrText by remember { mutableStateOf(set.avgHr?.toString() ?: "") }

    fun submit(markCompleted: Boolean) {
        val totalSec = ((minText.toIntOrNull() ?: 0) * 60 + (secText.toIntOrNull() ?: 0)).coerceAtLeast(1)
        onConfirm(
            totalSec,
            inclineText.toDoubleOrNull(),
            speedText.toDoubleOrNull(),
            hrText.toIntOrNull(),
            markCompleted
        )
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("调整有氧 · $exerciseName", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(10, 15, 20, 25, 30, 35, 40, 45, 60).forEach { m ->
                    GymGoChip(
                        text = "${m}分",
                        selected = minText == m.toString() && (secText == "0" || secText.isBlank()),
                        accentColor = colors.accentBlue,
                        onClick = {
                            minText = m.toString()
                            secText = "0"
                        }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = minText,
                    onValueChange = { minText = it.filter(Char::isDigit) },
                    label = { Text("分钟") },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = secText,
                    onValueChange = { secText = it.filter(Char::isDigit) },
                    label = { Text("秒") },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = inclineText,
                    onValueChange = { inclineText = it },
                    label = { Text("坡度 %") },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = speedText,
                    onValueChange = { speedText = it },
                    label = { Text("速度 km/h") },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = hrText,
                onValueChange = { hrText = it.filter(Char::isDigit) },
                label = { Text("平均心率 (bpm)") },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceElevated,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(CircleShape)
                        .clickable { submit(markCompleted = false) }
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Text("仅保存时长", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                    }
                }
                Button(
                    onClick = { submit(markCompleted = true) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue, contentColor = colors.onAccentBlue),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) { Text("完成记录") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SingleSetQuickEditDialog(
    exerciseName: String,
    set: LoggedSetEntity,
    repRangeHint: String,
    resolvedRestSec: Int,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onEditWeightAndReps: () -> Unit,
    onEditRest: () -> Unit,
    onToggleWarmup: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = GymGoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Text(
                    text = if (set.isWarmup) "热身组 (W)" else "第 ${set.setIndex} 组",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(exerciseName, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
            }
            Spacer(Modifier.height(2.dp))
            val wLabel = set.weightKg?.let { "${DateUtils.formatWeight(it)} kg" } ?: "未设"
            val rLabel = set.reps?.let { "${it} 次" } ?: (repRangeHint.ifBlank { "-" })
            QuickActionRow(
                label = "修改本组重量 / 次数",
                value = "$wLabel × $rLabel",
                onClick = { onDismiss(); onEditWeightAndReps() }
            )
            QuickActionRow(
                label = "修改本组组间休息",
                value = if ((set.restSeconds ?: 0) > 0) "${set.restSeconds}s（单独）" else "${resolvedRestSec}s（跟随计划）",
                onClick = { onDismiss(); onEditRest() }
            )
            QuickActionRow(
                label = "组类型",
                value = if (set.isWarmup) "热身组 → 改正式组" else "正式组 → 标热身组 (W)",
                onClick = { onToggleWarmup(); onDismiss() }
            )
            if (canDelete) {
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.dangerRedContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDelete(); onDismiss() }
                ) {
                    Text(
                        text = "删除该组",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.dangerRed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    val colors = GymGoTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.outlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            Text(value, style = MaterialTheme.typography.labelLarge, color = colors.accentGreen)
        }
    }
}
