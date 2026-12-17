package com.gymgo.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymgo.app.domain.DateUtils
import com.gymgo.app.timer.ActiveTimerSnapshot
import com.gymgo.app.timer.TimerMode
import com.gymgo.app.ui.theme.GymGoTheme
import kotlinx.coroutines.delay

@Composable
fun ActiveTimerBanner(
    timer: ActiveTimerSnapshot?,
    onAdjust: (Long) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = GymGoTheme.colors
    AnimatedVisibility(
        visible = timer != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        val active = timer ?: return@AnimatedVisibility
        var remainingMs by remember(active.timerId, active.endElapsedRealtime) {
            mutableLongStateOf(active.remainingMs())
        }
        LaunchedEffect(active.timerId, active.endElapsedRealtime) {
            while (true) {
                val r = active.remainingMs()
                remainingMs = r
                if (r <= 0L) break
                delay(250L)
            }
        }

        val isCardio = active.mode == TimerMode.CARDIO
        val accent = if (isCardio) colors.accentBlue else colors.accentGreen
        val bg = if (isCardio) colors.accentBlueContainer else colors.accentGreenContainer
        val progress = if (active.totalDurationMs > 0L) {
            (remainingMs.toFloat() / active.totalDurationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val remainingSec = ((remainingMs + 999L) / 1000L).toInt()

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(16.dp),
            color = bg,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = DateUtils.formatDurationMmSs(remainingSec),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            lineHeight = 26.sp,
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = active.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surface.copy(alpha = 0.6f))
                                .padding(horizontal = 2.dp)
                        ) {
                            TextButton(
                                onClick = { onAdjust(-15_000L) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("-15", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.copy(alpha = 0.2f))
                                .padding(horizontal = 2.dp)
                        ) {
                            TextButton(
                                onClick = { onAdjust(15_000L) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("+15", color = accent, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        IconButton(onClick = onStop, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "停止计时",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = accent,
                    trackColor = colors.surfaceHighest.copy(alpha = 0.5f)
                )
            }
        }
    }
}
