package com.gymgo.app.ui.plan

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymgo.app.data.db.PlanCycleEntity
import com.gymgo.app.data.db.PlanCycleWithDays
import com.gymgo.app.data.model.PlanCycleJson
import com.gymgo.app.data.model.PlanDayJson
import com.gymgo.app.data.model.PlanStatus
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.ui.theme.GymGoTheme
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanListScreen(
    viewModel: PlanViewModel,
    onOpenEditor: (editingCycleId: Long?, draft: PlanCycleJson) -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val colors = GymGoTheme.colors
    val cycles by viewModel.cycles.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }

    var exportPreviewTitle by remember { mutableStateOf<String?>(null) }
    var exportPreviewJson by remember { mutableStateOf<String?>(null) }

    var pendingDeleteCycle by remember { mutableStateOf<PlanCycleEntity?>(null) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val readResult = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("无法读取所选文件")
        }
        readResult.onSuccess { content ->
            importText = content
            viewModel.importJson(content) { result ->
                result.onSuccess {
                    showImportDialog = false
                    importText = ""
                    importError = null
                    scope.launch { snackbarHostState.showSnackbar("已从文件导入计划") }
                }.onFailure { err ->
                    importError = err.message ?: "JSON 格式或计划内容有误"
                }
            }
        }.onFailure { err ->
            importError = err.message ?: "读取文件失败"
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val jsonToWrite = exportPreviewJson
        if (uri == null || jsonToWrite == null) return@rememberLauncherForActivityResult
        val writeResult = runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                writer.write(jsonToWrite)
            } ?: error("无法写入目标文件")
        }
        writeResult.onSuccess {
            scope.launch { snackbarHostState.showSnackbar("已导出 JSON 文件") }
        }.onFailure { err ->
            scope.launch { snackbarHostState.showSnackbar("导出失败：${err.message ?: "未知错误"}") }
        }
    }

    val sortedCycles = remember(cycles) {
        cycles.sortedWith(
            compareBy<PlanCycleWithDays> { item ->
                when (DateUtils.computePlanStatus(item.cycle.startDate, item.cycle.endDate)) {
                    PlanStatus.ACTIVE -> 0
                    PlanStatus.UPCOMING -> 1
                    PlanStatus.ENDED -> 2
                }
            }.thenByDescending { it.cycle.startDate }
                .thenByDescending { it.cycle.createdAt }
        )
    }

    Scaffold(
        containerColor = colors.bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bg)
                    .statusBarsPadding()
            ) {
                TopAppBar(
                    title = {
                        Text(
                            text = "计划管理",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                importError = null
                                showImportDialog = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = colors.accentBlue
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("导入 JSON", color = colors.accentBlue)
                        }
                        IconButton(
                            onClick = {
                                onOpenEditor(null, createBlankFourWeekDraft())
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "新建计划",
                                tint = colors.accentGreen
                            )
                        }
                    },
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.bg,
                        titleContentColor = colors.textPrimary
                    )
                )
            }
        }
    ) { innerPadding ->
        if (sortedCycles.isEmpty()) {
            PlanEmptyState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                onImportStarter = {
                    viewModel.importStarterPlan { result ->
                        result.onSuccess {
                            scope.launch { snackbarHostState.showSnackbar("已导入 4 周示例计划") }
                        }.onFailure { err ->
                            scope.launch { snackbarHostState.showSnackbar("导入失败：${err.message ?: "未知错误"}") }
                        }
                    }
                },
                onOpenPasteImport = {
                    importError = null
                    showImportDialog = true
                },
                onCreateBlank = {
                    onOpenEditor(null, createBlankFourWeekDraft())
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = sortedCycles,
                    key = { it.cycle.id }
                ) { cycleWithDays ->
                    PlanCycleCard(
                        cycleWithDays = cycleWithDays,
                        onEdit = {
                            viewModel.prepareEditDraft(cycleWithDays.cycle.id) { draft ->
                                onOpenEditor(cycleWithDays.cycle.id, draft)
                            }
                        },
                        onCopy = {
                            viewModel.prepareCopyDraft(cycleWithDays.cycle.id) { draft ->
                                onOpenEditor(null, draft)
                            }
                        },
                        onExport = {
                            viewModel.exportJson(cycleWithDays.cycle.id) { json ->
                                if (json != null) {
                                    clipboardManager.setText(AnnotatedString(json))
                                    exportPreviewTitle = cycleWithDays.cycle.title
                                    exportPreviewJson = json
                                    scope.launch {
                                        snackbarHostState.showSnackbar("已复制计划 JSON 到剪贴板")
                                    }
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("导出失败：未找到计划")
                                    }
                                }
                            }
                        },
                        onDelete = {
                            pendingDeleteCycle = cycleWithDays.cycle
                        }
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showImportDialog) {
        ImportPlanJsonDialog(
            jsonText = importText,
            errorText = importError,
            onJsonTextChange = {
                importText = it
                importError = null
            },
            onPickFile = {
                openDocumentLauncher.launch(arrayOf("application/json", "text/*"))
            },
            onLoadStarter = {
                viewModel.importStarterPlan { result ->
                    result.onSuccess {
                        showImportDialog = false
                        importText = ""
                        importError = null
                        scope.launch { snackbarHostState.showSnackbar("已加载 4 周示例计划") }
                    }.onFailure { err ->
                        importError = err.message ?: "加载示例计划失败"
                    }
                }
            },
            onConfirmImport = {
                viewModel.importJson(importText) { result ->
                    result.onSuccess {
                        showImportDialog = false
                        importText = ""
                        importError = null
                        scope.launch { snackbarHostState.showSnackbar("计划导入成功") }
                    }.onFailure { err ->
                        importError = err.message ?: "JSON 解析或校验失败"
                    }
                }
            },
            onDismiss = {
                showImportDialog = false
                importError = null
            }
        )
    }

    val previewJson = exportPreviewJson
    if (previewJson != null) {
        ExportPlanJsonDialog(
            title = exportPreviewTitle.orEmpty(),
            jsonText = previewJson,
            onCopy = {
                clipboardManager.setText(AnnotatedString(previewJson))
                scope.launch { snackbarHostState.showSnackbar("已复制到剪贴板") }
            },
            onExportFile = {
                val safeName = (exportPreviewTitle ?: "gymgo-plan")
                    .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
                    .ifBlank { "gymgo-plan" }
                createDocumentLauncher.launch("$safeName.json")
            },
            onDismiss = {
                exportPreviewJson = null
                exportPreviewTitle = null
            }
        )
    }

    val targetDelete = pendingDeleteCycle
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteCycle = null },
            containerColor = colors.surface,
            title = {
                Text("删除计划", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            },
            text = {
                Text(
                    text = "确定要删除「${targetDelete.title}」吗？\n已记录的历史训练数据不会受到影响，但该周期计划本身无法恢复。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCycle = null }) {
                    Text("取消", color = colors.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCycle(targetDelete.id)
                        pendingDeleteCycle = null
                        scope.launch {
                            snackbarHostState.showSnackbar("已删除计划「${targetDelete.title}」")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.dangerRedContainer,
                        contentColor = colors.dangerRed
                    )
                ) {
                    Text("确认删除")
                }
            }
        )
    }
}

@Composable
private fun PlanCycleCard(
    cycleWithDays: PlanCycleWithDays,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = GymGoTheme.colors
    val cycle = cycleWithDays.cycle
    val status = DateUtils.computePlanStatus(cycle.startDate, cycle.endDate)
    val start = DateUtils.parseIso(cycle.startDate)
    val end = DateUtils.parseIso(cycle.endDate)
    val totalDays = if (start != null && end != null && !end.isBefore(start)) {
        DateUtils.daysBetween(start, end) + 1
    } else {
        null
    }

    val trainingDaysCount = cycleWithDays.days.count { !it.day.isRestDay }
    val restDaysCount = (7 - trainingDaysCount).coerceAtLeast(0)

    var menuExpanded by remember { mutableStateOf(false) }

    val borderColor = if (status == PlanStatus.ACTIVE) {
        colors.accentGreen.copy(alpha = 0.45f)
    } else {
        colors.outlineSubtle
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = cycle.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                PlanStatusBadge(status = status)
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "更多操作",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 8.dp,
                        containerColor = colors.surface
                    ) {
                        DropdownMenuItem(
                            text = { Text("编辑", color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(Icons.Default.Edit, contentDescription = null, tint = colors.textSecondary)
                            },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("复制(续期/微调)", color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = colors.textSecondary)
                            },
                            onClick = {
                                menuExpanded = false
                                onCopy()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("导出 JSON", color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(Icons.Default.FileUpload, contentDescription = null, tint = colors.accentBlue)
                            },
                            onClick = {
                                menuExpanded = false
                                onExport()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("删除", color = colors.dangerRed) },
                            leadingIcon = {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = colors.dangerRed)
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            val dateText = buildString {
                append("${cycle.startDate} ~ ${cycle.endDate}")
                if (totalDays != null) {
                    append("  ·  共 $totalDays 天")
                }
            }
            Text(
                text = dateText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accentAmber
            )

            if (cycle.desc.isNotBlank()) {
                Text(
                    text = cycle.desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "$trainingDaysCount 训练日 / $restDaysCount 休息日",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )

            HorizontalDivider(color = colors.outlineSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.height(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.outlineSubtle),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("编辑", color = colors.textPrimary)
                }

                OutlinedButton(
                    onClick = onCopy,
                    modifier = Modifier.height(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.outlineSubtle),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.accentBlue
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("复制(续期/微调)", color = colors.accentBlue)
                }

                Spacer(modifier = Modifier.weight(1f))

                IconButton(onClick = onExport) {
                    Icon(
                        imageVector = Icons.Default.FileUpload,
                        contentDescription = "导出 JSON",
                        tint = colors.accentGreen
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "删除",
                        tint = colors.dangerRed
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanStatusBadge(status: PlanStatus) {
    val colors = GymGoTheme.colors
    val (bgColor, textColor) = when (status) {
        PlanStatus.ACTIVE -> colors.accentGreenContainer to colors.accentGreen
        PlanStatus.UPCOMING -> colors.accentBlueContainer to colors.accentBlue
        PlanStatus.ENDED -> colors.surfaceHighest to colors.textMuted
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PlanEmptyState(
    modifier: Modifier = Modifier,
    onImportStarter: () -> Unit,
    onOpenPasteImport: () -> Unit,
    onCreateBlank: () -> Unit
) {
    val colors = GymGoTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = colors.accentGreen,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "还没有训练计划",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "可以一键导入内置的 4 周上/下肢分化示例计划，或者粘贴 AI 生成的 JSON 计划、手动创建空白周期。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onImportStarter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentGreen,
                        contentColor = colors.onAccentGreen
                    )
                ) {
                    Text("导入 4 周示例计划", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onOpenPasteImport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.outlineSubtle)
                ) {
                    Text("粘贴 JSON 导入", color = colors.accentBlue)
                }
                TextButton(
                    onClick = onCreateBlank,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("创建空白计划", color = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ImportPlanJsonDialog(
    jsonText: String,
    errorText: String?,
    onJsonTextChange: (String) -> Unit,
    onPickFile: () -> Unit,
    onLoadStarter: () -> Unit,
    onConfirmImport: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = GymGoTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text("导入训练计划 JSON", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPickFile,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) {
                        Text("从文件导入", color = colors.accentBlue, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onLoadStarter,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) {
                        Text("加载示例计划", color = colors.accentGreen, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedTextField(
                    value = jsonText,
                    onValueChange = onJsonTextChange,
                    label = { Text("粘贴计划 JSON 内容") },
                    placeholder = { Text("{ \"title\": \"...\", \"startDate\": \"2026-01-01\", ... }") },
                    minLines = 6,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.dangerRed
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmImport,
                enabled = jsonText.isNotBlank()
            ) {
                Text("导入")
            }
        }
    )
}

@Composable
private fun ExportPlanJsonDialog(
    title: String,
    jsonText: String,
    onCopy: () -> Unit,
    onExportFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = GymGoTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column {
                Text("导出计划 JSON", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                if (title.isNotBlank()) {
                    Text(title, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "已自动复制到剪贴板，也可直接保存为 .json 文件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accentGreen
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.outlineSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 260.dp)
                ) {
                    Text(
                        text = jsonText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.textPrimary,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onDismiss) {
                    Text("关闭", color = colors.textSecondary)
                }
                TextButton(onClick = onCopy) {
                    Text("复制", color = colors.accentBlue)
                }
            }
        },
        confirmButton = {
            Button(onClick = onExportFile) {
                Text("导出文件")
            }
        }
    )
}

private fun createBlankFourWeekDraft(): PlanCycleJson {
    val monday = DateUtils.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val end = monday.plusWeeks(4).minusDays(1)
    val days = (1..7).map { dow ->
        val isSunday = dow == 7
        PlanDayJson(
            dayOfWeek = dow,
            title = if (isSunday) "休息日" else "${DateUtils.dayOfWeekLabel(dow)}训练",
            summary = "",
            isRestDay = isSunday
        )
    }
    return PlanCycleJson(
        title = "新训练计划",
        desc = "",
        startDate = DateUtils.formatIso(monday),
        endDate = DateUtils.formatIso(end),
        days = days
    )
}
