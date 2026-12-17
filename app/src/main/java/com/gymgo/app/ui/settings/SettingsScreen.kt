package com.gymgo.app.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymgo.app.data.prefs.AppThemeMode
import com.gymgo.app.data.prefs.DEFAULT_WEBDAV_SUBDIR
import com.gymgo.app.data.prefs.LiveUpdatePillMode
import com.gymgo.app.data.prefs.SetCheckMode
import com.gymgo.app.data.prefs.WebDavConfig
import com.gymgo.app.data.repo.WebDavRepository
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.shortcut.LekeLaunchOutcome
import com.gymgo.app.shortcut.LekeLauncher
import com.gymgo.app.shortcut.LekeShortcutAccessibilityService
import com.gymgo.app.shortcut.LekeTarget
import com.gymgo.app.timer.TimerCompletionHandler
import com.gymgo.app.timer.TimerNotificationAdapter
import com.gymgo.app.ui.components.GymGoChip
import com.gymgo.app.ui.components.GymGoSegmentedControl
import com.gymgo.app.ui.theme.GymGoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Suppress("DEPRECATION")
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    notificationAdapter: TimerNotificationAdapter,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = GymGoTheme.colors

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedRange by viewModel.selectedRange.collectAsStateWithLifecycle()
    val selectedFormat by viewModel.selectedFormat.collectAsStateWithLifecycle()
    val generatedPreview by viewModel.generatedPreview.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember { mutableStateOf(hasNotificationAccess(context)) }
    var canPostPromoted by remember { mutableStateOf(notificationAdapter.canPostPromoted()) }
    var canScheduleExactAlarm by remember { mutableStateOf(hasExactAlarmAccess(context)) }

    var previewExpanded by remember { mutableStateOf(true) }
    var pendingJsonImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingDbImportUri by remember { mutableStateOf<Uri?>(null) }
    var showWebDavRestoreConfirm by remember { mutableStateOf(false) }

    var goalDraft by remember { mutableStateOf(settings.fitnessGoal) }
    var lastSyncedGoal by remember { mutableStateOf(settings.fitnessGoal) }
    LaunchedEffect(settings.fitnessGoal) {
        if (settings.fitnessGoal != lastSyncedGoal) {
            if (goalDraft == lastSyncedGoal || goalDraft.isEmpty()) {
                goalDraft = settings.fitnessGoal
            }
            lastSyncedGoal = settings.fitnessGoal
        }
    }

    var webDavUrl by remember { mutableStateOf(settings.webDav.url) }
    var webDavDirectory by remember { mutableStateOf(settings.webDav.directory) }
    var webDavUsername by remember { mutableStateOf(settings.webDav.username) }
    var webDavPassword by remember { mutableStateOf(settings.webDav.password) }
    var lastSyncedWebDav by remember { mutableStateOf(settings.webDav) }
    var webDavPasswordVisible by remember { mutableStateOf(false) }
    LaunchedEffect(settings.webDav) {
        if (settings.webDav != lastSyncedWebDav) {
            if (webDavUrl == lastSyncedWebDav.url || webDavUrl.isEmpty()) {
                webDavUrl = settings.webDav.url
            }
            if (webDavDirectory == lastSyncedWebDav.directory) {
                webDavDirectory = settings.webDav.directory
            }
            if (webDavUsername == lastSyncedWebDav.username || webDavUsername.isEmpty()) {
                webDavUsername = settings.webDav.username
            }
            if (webDavPassword == lastSyncedWebDav.password || webDavPassword.isEmpty()) {
                webDavPassword = settings.webDav.password
            }
            lastSyncedWebDav = settings.webDav
        }
    }
    val currentWebDavConfig = WebDavConfig(
        url = webDavUrl,
        directory = webDavDirectory,
        username = webDavUsername,
        password = webDavPassword
    )

    DisposableEffect(lifecycleOwner, notificationAdapter) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = hasNotificationAccess(context)
                canPostPromoted = notificationAdapter.canPostPromoted()
                canScheduleExactAlarm = hasExactAlarmAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.exportFullJson { json ->
            scope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                            writer.write(json)
                        } ?: error("无法写入目标文件")
                    }
                }
                snackbarHostState.showSnackbar(
                    if (writeResult.isSuccess) {
                        "全量 JSON 备份已导出"
                    } else {
                        "导出失败：${writeResult.exceptionOrNull()?.message ?: "未知错误"}"
                    }
                )
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingJsonImportUri = uri
        }
    }

    val exportDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.exportDb(uri) { result ->
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (result.isSuccess) {
                        "数据库备份已导出"
                    } else {
                        "数据库导出失败：${result.exceptionOrNull()?.message ?: "未知错误"}"
                    }
                )
            }
        }
    }

    val importDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingDbImportUri = uri
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bg)
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)
        ) {
            Text(
                text = "设置与备份",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "管理外观主题、计时提醒、实况通知权限、AI 复盘导出与云端/本地备份",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.bg),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

        if (isBusy) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp)),
                    color = colors.accentGreen,
                    trackColor = colors.surfaceElevated
                )
            }
        }

        // Section 0: 外观与显示
        item {
            SettingsSectionCard(
                title = "外观与显示",
                icon = Icons.Rounded.Palette,
                iconTint = colors.accentPurple
            ) {
                Text(
                    text = "主题模式",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                val themeModes = AppThemeMode.entries
                GymGoSegmentedControl(
                    options = themeModes.map { it.label },
                    selectedIndex = themeModes.indexOf(settings.themeMode).coerceAtLeast(0),
                    onSelect = { index -> viewModel.setThemeMode(themeModes[index]) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                SectionDivider()
                SettingsSwitchRow(
                    title = "训练页保持屏幕常亮",
                    subtitle = "在「今日训练」页面时防止自动息屏",
                    checked = settings.keepScreenOnDuringWorkout,
                    onCheckedChange = viewModel::setKeepScreenOn
                )
            }
        }

        // Section 1: 训练交互与计时提醒
        item {
            SettingsSectionCard(
                title = "训练交互与计时提醒",
                icon = Icons.Rounded.Timer,
                iconTint = colors.accentGreen
            ) {
                Text(
                    text = "组数打卡操作逻辑",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = settings.setCheckMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                val checkModes = SetCheckMode.entries
                GymGoSegmentedControl(
                    options = checkModes.map { it.label },
                    selectedIndex = checkModes.indexOf(settings.setCheckMode).coerceAtLeast(0),
                    onSelect = { index -> viewModel.setSetCheckMode(checkModes[index]) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                SectionDivider()
                SettingsSwitchRow(
                    title = "勾选组后自动启动组间倒计时",
                    subtitle = "完成一组力量动作后自动进入组间休息计时",
                    checked = settings.autoStartRestTimer,
                    onCheckedChange = viewModel::setAutoStart
                )
                SectionDivider()
                SettingsSwitchRow(
                    title = "倒计时结束震动提醒",
                    subtitle = "休息或有氧计时结束时触发短震动反馈",
                    checked = settings.vibrateOnTimerFinish,
                    onCheckedChange = viewModel::setVibrate
                )
                SectionDivider()
                SettingsSwitchRow(
                    title = "倒计时结束提示音",
                    subtitle = "由应用直接播放内置三声提示音（走闹钟音量，不依赖系统通知铃声）",
                    checked = settings.soundOnTimerFinish,
                    onCheckedChange = viewModel::setSound
                )
                SectionDivider()
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "默认组间休息时长（仅兜底）",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${settings.defaultRestSeconds}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accentGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(60, 90, 120, 150, 180).forEach { seconds ->
                            GymGoChip(
                                text = "${seconds}s",
                                selected = settings.defaultRestSeconds == seconds,
                                onClick = { viewModel.setDefaultRestSeconds(seconds) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val ok = TimerCompletionHandler.sendTestAlert(
                                context = context,
                                soundOn = settings.soundOnTimerFinish,
                                vibrateOn = settings.vibrateOnTimerFinish
                            )
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (ok) "已播放内置提示音/震动（走闹钟音量，按当前开关触发）" else "发送失败，请先开启通知权限"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                    ) { Text("测试响铃 / 震动提醒", color = colors.textPrimary) }
                }
            }
        }

        // Section 2: 系统权限与实况通知
        item {
            SettingsSectionCard(
                title = "系统权限与实况通知",
                icon = Icons.Rounded.NotificationsActive,
                iconTint = colors.accentBlue
            ) {
                PermissionRow(
                    icon = Icons.Rounded.Notifications,
                    title = "通知权限",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        "用于展示常驻倒计时通知与结束提醒（Android 13+）"
                    } else {
                        "用于展示常驻倒计时通知与结束提醒"
                    },
                    badgeText = if (hasNotificationPermission) "已开启" else "未开启",
                    badgeColor = if (hasNotificationPermission) colors.accentGreen else colors.dangerRed,
                    onClick = { openAppNotificationSettings(context) }
                )
                SectionDivider()
                if (Build.VERSION.SDK_INT >= 36) {
                    PermissionRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "实时更新胶囊 / Live Updates",
                        subtitle = "开启后可在状态栏胶囊与锁屏实况卡片持续显示倒计时",
                        badgeText = if (canPostPromoted) "已开启" else "未开启",
                        badgeColor = if (canPostPromoted) colors.accentGreen else colors.accentAmber,
                        onClick = { openPromotionNotificationSettings(context) }
                    )
                    SectionDivider()
                    Column(modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)) {
                        Text(
                            text = "实况胶囊刷新模式",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = settings.liveUpdatePillMode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val pillModes = LiveUpdatePillMode.entries
                        GymGoSegmentedControl(
                            options = pillModes.map { it.label },
                            selectedIndex = pillModes.indexOf(settings.liveUpdatePillMode).coerceAtLeast(0),
                            onSelect = { idx -> viewModel.setLiveUpdatePillMode(pillModes[idx]) }
                        )
                    }
                } else {
                    PermissionRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "实时更新胶囊 / Live Updates",
                        subtitle = "系统版本 < Android 16，已自动使用常驻倒计时通知",
                        badgeText = "已开启",
                        badgeColor = colors.accentBlue,
                        onClick = { openAppNotificationSettings(context) }
                    )
                }
                SectionDivider()
                PermissionRow(
                    icon = Icons.Rounded.Alarm,
                    title = "精确闹钟权限（可选）",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "仅用于防止长时间息屏 Doze 导致提醒延迟；不开启时亮屏仍会正常响铃震动"
                    } else {
                        "当前系统版本默认允许精确计时唤醒"
                    },
                    badgeText = if (canScheduleExactAlarm) "已开启" else "未开启",
                    badgeColor = if (canScheduleExactAlarm) colors.accentGreen else colors.accentAmber,
                    onClick = { openExactAlarmSettings(context) }
                )
            }
        }

        // Section 2.2: 乐刻快捷直达
        item {
            var showLeke by remember(settings.showLekeShortcuts) { mutableStateOf(settings.showLekeShortcuts) }
            var doorUri by remember(settings.lekeDoorUri) { mutableStateOf(settings.lekeDoorUri) }
            var scanUri by remember(settings.lekeScanUri) { mutableStateOf(settings.lekeScanUri) }

            SettingsSectionCard(
                title = "乐刻快捷直达",
                icon = Icons.Rounded.QrCodeScanner,
                iconTint = colors.accentBlue
            ) {
                Text(
                    text = "一键直达开门码/扫一扫，绕开开屏广告（深链可自定义）",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                Spacer(Modifier.height(6.dp))
                SettingsSwitchRow(
                    title = "在「今日训练」顶栏显示快捷图标",
                    subtitle = "点击右上角二维码/扫码图标直接唤起乐刻",
                    checked = showLeke,
                    onCheckedChange = {
                        showLeke = it
                        viewModel.saveLekeShortcuts(it, doorUri, scanUri)
                    }
                )
                SectionDivider()
                val a11yEnabled = LekeShortcutAccessibilityService.isConnected
                PermissionRow(
                    icon = Icons.Rounded.QrCodeScanner,
                    title = "无障碍一键直达（可选）",
                    subtitle = "仅在点击快捷图标后的 8 秒内激活，自动跳过开屏广告并点目标按钮；平时完全休眠",
                    badgeText = if (a11yEnabled) "已开启" else "去开启",
                    badgeColor = if (a11yEnabled) colors.accentGreen else colors.accentBlue,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }
                )
                SectionDivider()
                OutlinedTextField(
                    value = doorUri,
                    onValueChange = { doorUri = it },
                    label = { Text("开门码深链") },
                    singleLine = true,
                    colors = settingsTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = scanUri,
                    onValueChange = { scanUri = it },
                    label = { Text("扫一扫深链") },
                    singleLine = true,
                    colors = settingsTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (LekeLauncher.launch(context, LekeTarget.OPEN_DOOR, doorUri) == LekeLaunchOutcome.NOT_INSTALLED) {
                                scope.launch { snackbarHostState.showSnackbar("未检测到乐刻运动 App") }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("测开门码", color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(
                        onClick = {
                            if (LekeLauncher.launch(context, LekeTarget.SCAN_QR, scanUri) == LekeLaunchOutcome.NOT_INSTALLED) {
                                scope.launch { snackbarHostState.showSnackbar("未检测到乐刻运动 App") }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("测扫一扫", color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Button(
                        onClick = {
                            viewModel.saveLekeShortcuts(showLeke, doorUri, scanUri) {
                                scope.launch { snackbarHostState.showSnackbar("乐刻深链已保存") }
                            }
                        },
                        modifier = Modifier.height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentGreen,
                            contentColor = colors.onAccentGreen
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                    ) { Text("保存", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
        }

        // Section 2.5: 健身目标与 AI 背景
        item {
            SettingsSectionCard(
                title = "健身目标与 AI 背景",
                icon = Icons.Rounded.Flag,
                iconTint = colors.accentGreen
            ) {
                OutlinedTextField(
                    value = goalDraft,
                    onValueChange = { goalDraft = it },
                    placeholder = {
                        Text(
                            text = "填写你的阶段目标、重点部位、伤病禁忌等，导出 AI 复盘包时会自动附带...",
                            color = colors.textMuted
                        )
                    },
                    minLines = 3,
                    maxLines = 8,
                    colors = settingsTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            viewModel.saveFitnessGoal(goalDraft) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("健身目标已保存")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentGreen,
                            contentColor = colors.onAccentGreen
                        )
                    ) {
                        Text("保存目标", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Section 3: AI 复盘一键导出
        item {
            SettingsSectionCard(
                title = "AI 复盘一键导出",
                icon = Icons.Rounded.AutoAwesome,
                iconTint = colors.accentAmber
            ) {
                Text(
                    text = "导出范围",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportRange.entries.forEach { range ->
                        GymGoChip(
                            text = range.label,
                            selected = selectedRange == range,
                            onClick = { viewModel.selectRange(range) },
                            accentColor = colors.accentAmber
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "导出格式",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportFormat.entries.forEach { format ->
                        GymGoChip(
                            text = format.label,
                            selected = selectedFormat == format,
                            onClick = { viewModel.selectFormat(format) },
                            accentColor = colors.accentBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            viewModel.generateAiReview { text ->
                                previewExpanded = true
                                clipboardManager.setText(AnnotatedString(text))
                                scope.launch {
                                    snackbarHostState.showSnackbar("AI 复盘内容已生成并复制到剪贴板")
                                }
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentGreen,
                            contentColor = colors.onAccentGreen
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "生成并复制到剪贴板",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.generateAiReview { text ->
                                previewExpanded = true
                                sharePlainText(context, text)
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.textPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("分享")
                    }
                }

                if (generatedPreview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.outlineSubtle)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { previewExpanded = !previewExpanded }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "导出内容预览（${selectedFormat.label}）",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                                Icon(
                                    imageVector = if (previewExpanded) {
                                        Icons.Rounded.ExpandLess
                                    } else {
                                        Icons.Rounded.ExpandMore
                                    },
                                    contentDescription = if (previewExpanded) "收起预览" else "展开预览",
                                    tint = colors.textSecondary
                                )
                            }

                            AnimatedVisibility(visible = previewExpanded) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.bg)
                                        .heightIn(max = 180.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = generatedPreview,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            lineHeight = 18.sp
                                        ),
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 4: 全量备份与恢复
        item {
            SettingsSectionCard(
                title = "全量备份与恢复",
                icon = Icons.Rounded.Storage,
                iconTint = colors.accentBlue
            ) {
                Text(
                    text = "所有数据仅存储于本地，恢复操作将覆盖当前已有计划、训练和围度数据。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))

                BackupActionButton(
                    icon = Icons.Rounded.Backup,
                    title = "导出全量 JSON",
                    subtitle = "包含全部训练计划、训练日志与身体围度数据",
                    tint = colors.accentGreen,
                    enabled = !isBusy,
                    onClick = {
                        exportJsonLauncher.launch("gymgo-backup-${DateUtils.todayIso()}.json")
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                BackupActionButton(
                    icon = Icons.Rounded.UploadFile,
                    title = "导入全量 JSON",
                    subtitle = "从 JSON 备份文件恢复（将覆盖当前数据）",
                    tint = colors.accentAmber,
                    enabled = !isBusy,
                    onClick = {
                        importJsonLauncher.launch(arrayOf("application/json", "text/*"))
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                BackupActionButton(
                    icon = Icons.Rounded.Storage,
                    title = "备份数据库 (.db)",
                    subtitle = "直接导出 SQLite 原始数据库文件",
                    tint = colors.accentBlue,
                    enabled = !isBusy,
                    onClick = {
                        exportDbLauncher.launch("gymgo-backup-${DateUtils.todayIso()}.db")
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                BackupActionButton(
                    icon = Icons.Rounded.Restore,
                    title = "恢复数据库 (.db)",
                    subtitle = "从 .db 文件完整恢复本地数据库（将覆盖当前数据）",
                    tint = colors.dangerRed,
                    enabled = !isBusy,
                    onClick = {
                        importDbLauncher.launch(arrayOf("*/*"))
                    }
                )
            }
        }

        // Section 5: WebDAV 云端备份
        item {
            val lastSyncFormatted = remember(settings.lastWebDavSyncMillis) {
                if (settings.lastWebDavSyncMillis > 0L) {
                    Instant.ofEpochMilli(settings.lastWebDavSyncMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                } else {
                    null
                }
            }
            SettingsSectionCard(
                title = "WebDAV 云端备份",
                icon = Icons.Rounded.CloudSync,
                iconTint = colors.accentPurple
            ) {
                OutlinedTextField(
                    value = webDavUrl,
                    onValueChange = { webDavUrl = it },
                    label = { Text("服务器地址 URL") },
                    placeholder = {
                        Text("https://dav.jianguoyun.com/dav/", color = colors.textMuted)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = settingsTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = webDavDirectory,
                    onValueChange = { webDavDirectory = it },
                    label = { Text("备份子目录（默认 $DEFAULT_WEBDAV_SUBDIR）") },
                    placeholder = {
                        Text(DEFAULT_WEBDAV_SUBDIR, color = colors.textMuted)
                    },
                    singleLine = true,
                    colors = settingsTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                WebDavRepository.previewBackupPath(webDavUrl, webDavDirectory)?.let { preview ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "实际路径：$preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = webDavUsername,
                    onValueChange = { webDavUsername = it },
                    label = { Text("用户名 / 邮箱") },
                    singleLine = true,
                    colors = settingsTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = webDavPassword,
                    onValueChange = { webDavPassword = it },
                    label = { Text("密码 / 应用专用密码") },
                    singleLine = true,
                    visualTransformation = if (webDavPasswordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { webDavPasswordVisible = !webDavPasswordVisible }) {
                            Icon(
                                imageVector = if (webDavPasswordVisible) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = if (webDavPasswordVisible) "隐藏密码" else "显示密码",
                                tint = colors.textSecondary
                            )
                        }
                    },
                    colors = settingsTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (lastSyncFormatted != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "上次同步：$lastSyncFormatted",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.testWebDav(currentWebDavConfig) { result ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        result.getOrElse { "连接失败：${it.message ?: "未知错误"}" }
                                    )
                                }
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outlineSubtle),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.textPrimary
                        )
                    ) {
                        Text(
                            text = "测试连接",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.uploadWebDavBackup(currentWebDavConfig) { result ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (result.isSuccess) {
                                            "已上传备份到 WebDAV"
                                        } else {
                                            "上传失败：${result.exceptionOrNull()?.message ?: "未知错误"}"
                                        }
                                    )
                                }
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentGreen,
                            contentColor = colors.onAccentGreen
                        )
                    ) {
                        Text(
                            text = "上传备份",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = { showWebDavRestoreConfirm = true },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.dangerRed.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.dangerRed
                        )
                    ) {
                        Text(
                            text = "云端恢复",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Footer
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "GymGo · 纯离线个人训练记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
    }

    if (showWebDavRestoreConfirm) {
        OverwriteConfirmDialog(
            title = "确认从 WebDAV 云端恢复？",
            message = "从云端下载最新备份将清空并覆盖当前的训练计划、训练记录及身体围度数据，且无法撤销。",
            onDismiss = { showWebDavRestoreConfirm = false },
            onConfirm = {
                showWebDavRestoreConfirm = false
                viewModel.restoreWebDavBackup(currentWebDavConfig) { result ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (result.isSuccess) {
                                "已从 WebDAV 恢复最新备份"
                            } else {
                                "云端恢复失败：${result.exceptionOrNull()?.message ?: "未知错误"}"
                            }
                        )
                    }
                }
            }
        )
    }

    pendingJsonImportUri?.let { uri ->
        OverwriteConfirmDialog(
            title = "确认导入全量 JSON？",
            message = "导入全量 JSON 备份将清空并覆盖当前的训练计划、训练记录及身体围度数据，且无法撤销。",
            onDismiss = { pendingJsonImportUri = null },
            onConfirm = {
                pendingJsonImportUri = null
                scope.launch {
                    val readResult = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                                reader.readText()
                            } ?: error("无法读取所选 JSON 文件")
                        }
                    }
                    readResult.onSuccess { raw ->
                        viewModel.importFullJson(raw) { result ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (result.isSuccess) {
                                        "全量 JSON 备份已恢复"
                                    } else {
                                        "导入失败：${result.exceptionOrNull()?.message ?: "文件格式无效"}"
                                    }
                                )
                            }
                        }
                    }.onFailure { error ->
                        snackbarHostState.showSnackbar(
                            "读取失败：${error.message ?: "无法打开文件"}"
                        )
                    }
                }
            }
        )
    }

    pendingDbImportUri?.let { uri ->
        OverwriteConfirmDialog(
            title = "确认恢复数据库 (.db)？",
            message = "恢复 SQLite 数据库文件将直接替换当前的全部本地数据，且无法撤销。建议先执行一次备份。",
            onDismiss = { pendingDbImportUri = null },
            onConfirm = {
                pendingDbImportUri = null
                viewModel.importDb(uri) { result ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (result.isSuccess) {
                                "数据库恢复成功"
                            } else {
                                "恢复失败：${result.exceptionOrNull()?.message ?: "无效的数据库文件"}"
                            }
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun settingsTextFieldColors() = GymGoTheme.colors.let { colors ->
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accentGreen,
        unfocusedBorderColor = colors.outlineSubtle,
        focusedContainerColor = colors.surfaceElevated,
        unfocusedContainerColor = colors.surfaceElevated,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.accentGreen,
        unfocusedLabelColor = colors.textSecondary,
        cursorColor = colors.accentGreen
    )
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = GymGoTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SectionDivider() {
    val colors = GymGoTheme.colors
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 4.dp),
        thickness = 1.dp,
        color = colors.outlineSubtle.copy(alpha = 0.7f)
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = GymGoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccentGreen,
                checkedTrackColor = colors.accentGreen,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceElevated,
                uncheckedBorderColor = colors.outlineSubtle
            )
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    onClick: () -> Unit
) {
    val colors = GymGoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = badgeColor.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "前往系统设置",
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun BackupActionButton(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = GymGoTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.outlineSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) colors.textPrimary else colors.textSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun OverwriteConfirmDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = GymGoTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.dangerRed,
                    contentColor = colors.onDangerRed
                )
            ) {
                Text("确认覆盖", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

private fun hasNotificationAccess(context: Context): Boolean {
    val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        granted && notificationsEnabled
    } else {
        notificationsEnabled
    }
}

private fun hasExactAlarmAccess(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        alarmManager?.canScheduleExactAlarms() == true
    } else {
        true
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    if (runCatching { context.startActivity(intent) }.isFailure) {
        openAppDetailsSettings(context)
    }
}

private fun openPromotionNotificationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= 36) {
        val promoIntent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        if (runCatching { context.startActivity(promoIntent) }.isSuccess) {
            return
        }
    }
    openAppNotificationSettings(context)
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        if (runCatching { context.startActivity(intent) }.isFailure) {
            openAppDetailsSettings(context)
        }
    } else {
        openAppDetailsSettings(context)
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    runCatching { context.startActivity(intent) }
}

private fun sharePlainText(context: Context, text: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(sendIntent, "分享 AI 训练复盘")
    runCatching { context.startActivity(chooser) }
}
