package com.gymgo.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymgo.app.ui.components.GymGoSegmentedControl
import com.gymgo.app.ui.theme.GymGoTheme

@Composable
fun StatsScreen(viewModel: StatsViewModel) {
    val colors = GymGoTheme.colors
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("训练统计", "身体与睡眠")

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
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = "数据与复盘",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(10.dp))
            GymGoSegmentedControl(
                options = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.outlineSubtle)

        if (selectedTab == 0) {
            TrainingStatsTab(viewModel = viewModel)
        } else {
            BodySleepTab(viewModel = viewModel)
        }
    }
}
