package com.gymgo.app.ui.navigation

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.InsertChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gymgo.app.data.model.PlanCycleJson
import com.gymgo.app.di.AppContainer
import com.gymgo.app.timer.TimerStateHolder
import com.gymgo.app.timer.WorkoutTimerService
import com.gymgo.app.ui.components.ActiveTimerBanner
import com.gymgo.app.ui.plan.PlanEditorScreen
import com.gymgo.app.ui.plan.PlanListScreen
import com.gymgo.app.ui.plan.PlanViewModel
import com.gymgo.app.ui.settings.SettingsScreen
import com.gymgo.app.ui.settings.SettingsViewModel
import com.gymgo.app.ui.stats.StatsScreen
import com.gymgo.app.ui.stats.StatsViewModel
import com.gymgo.app.ui.theme.GymGoTheme
import com.gymgo.app.ui.today.TodayScreen
import com.gymgo.app.ui.today.TodayViewModel

private enum class MainTab(val label: String, val icon: ImageVector) {
    TODAY("今日训练", Icons.Rounded.FitnessCenter),
    PLAN("计划", Icons.Rounded.CalendarMonth),
    STATS("数据", Icons.Rounded.InsertChart),
    SETTINGS("设置", Icons.Rounded.Settings)
}

@Composable
fun GymGoApp(
    container: AppContainer,
    keepScreenOnDuringWorkout: Boolean = false
) {
    val colors = GymGoTheme.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(MainTab.TODAY) }
    var planEditorState by remember { mutableStateOf<Pair<Long?, PlanCycleJson>?>(null) }

    val shouldKeepScreenOn = keepScreenOnDuringWorkout && currentTab == MainTab.TODAY && planEditorState == null
    DisposableEffect(context, shouldKeepScreenOn) {
        val window = (context as? Activity)?.window
        if (shouldKeepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val activeTimer by TimerStateHolder.activeTimer.collectAsStateWithLifecycle()

    val todayVm: TodayViewModel = viewModel(
        factory = TodayViewModel.factory(
            appContext = context.applicationContext,
            workoutRepository = container.workoutRepository,
            planRepository = container.planRepository,
            settingsDataStore = container.settingsDataStore,
            dbEpoch = container.dbEpoch
        )
    )
    val planVm: PlanViewModel = viewModel(
        factory = PlanViewModel.factory(container.planRepository)
    )
    val statsVm: StatsViewModel = viewModel(
        factory = StatsViewModel.factory(
            workoutRepository = container.workoutRepository,
            planRepository = container.planRepository,
            bodyMetricRepository = container.bodyMetricRepository,
            dbEpoch = container.dbEpoch
        )
    )
    val settingsVm: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(
            settingsDataStore = container.settingsDataStore,
            exportBackupRepository = container.exportBackupRepository,
            planRepository = container.planRepository,
            webDavRepository = container.webDavRepository
        )
    )

    val editor = planEditorState
    if (editor != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            PlanEditorScreen(
                initialDraft = editor.second,
                editingCycleId = editor.first,
                viewModel = planVm,
                onBack = { planEditorState = null },
                onSaved = { planEditorState = null }
            )
        }
        return
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
        containerColor = colors.bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Surface(
                color = colors.surface,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.outlineSubtle)
                    NavigationBar(
                        containerColor = colors.surface,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets(0, 0, 0, 0)
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.accentGreen,
                                    selectedTextColor = colors.accentGreen,
                                    indicatorColor = colors.accentGreenContainer,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        val bottomPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottomPadding)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(bottomPadding)
                    .imePadding()
            ) {
                when (currentTab) {
                    MainTab.TODAY -> TodayScreen(
                        viewModel = todayVm,
                        snackbarHostState = snackbarHostState,
                        onNavigateToPlans = { currentTab = MainTab.PLAN }
                    )

                    MainTab.PLAN -> PlanListScreen(
                        viewModel = planVm,
                        onOpenEditor = { editingId, draft ->
                            planEditorState = editingId to draft
                        },
                        snackbarHostState = snackbarHostState
                    )

                    MainTab.STATS -> StatsScreen(viewModel = statsVm)

                    MainTab.SETTINGS -> SettingsScreen(
                        viewModel = settingsVm,
                        notificationAdapter = container.timerNotificationAdapter,
                        snackbarHostState = snackbarHostState
                    )
                }
            }
            // Float above scrolling content (outside bottomBar) so margins around rounded corners stay transparent.
            ActiveTimerBanner(
                timer = activeTimer,
                onAdjust = { delta -> WorkoutTimerService.adjustTimer(context, delta) },
                onStop = { WorkoutTimerService.stopTimer(context) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
