package com.gymgo.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class GymGoColors(
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighest: Color,
    val outlineSubtle: Color,
    val outlineStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentGreen: Color,
    val onAccentGreen: Color,
    val accentGreenContainer: Color,
    val accentBlue: Color,
    val onAccentBlue: Color,
    val accentBlueContainer: Color,
    val accentAmber: Color,
    val accentAmberContainer: Color,
    val accentPurple: Color,
    val dangerRed: Color,
    val onDangerRed: Color,
    val dangerRedContainer: Color,
    val isDark: Boolean
)

val DarkGymGoColors = GymGoColors(
    bg = Color(0xFF0E1116),
    surface = Color(0xFF161B22),
    surfaceElevated = Color(0xFF1D242E),
    surfaceHighest = Color(0xFF252E3B),
    outlineSubtle = Color(0xFF2A3240),
    outlineStrong = Color(0xFF3B4658),
    textPrimary = Color(0xFFF3F6FA),
    textSecondary = Color(0xFF9AA5B4),
    textMuted = Color(0xFF6B7686),
    accentGreen = Color(0xFF4ADE80),
    onAccentGreen = Color(0xFF052E16),
    accentGreenContainer = Color(0xFF123322),
    accentBlue = Color(0xFF38BDF8),
    onAccentBlue = Color(0xFF082032),
    accentBlueContainer = Color(0xFF102A3A),
    accentAmber = Color(0xFFFBBF24),
    accentAmberContainer = Color(0xFF33270D),
    accentPurple = Color(0xFFA78BFA),
    dangerRed = Color(0xFFF87171),
    onDangerRed = Color(0xFF2D0A0C),
    dangerRedContainer = Color(0xFF3B1518),
    isDark = true
)

val LightGymGoColors = GymGoColors(
    bg = Color(0xFFF3F5F8),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEEF2F6),
    surfaceHighest = Color(0xFFE2E8F0),
    outlineSubtle = Color(0xFFD5DDE7),
    outlineStrong = Color(0xFFB4C0CF),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    accentGreen = Color(0xFF16A34A),
    onAccentGreen = Color(0xFFFFFFFF),
    accentGreenContainer = Color(0xFFDCFCE7),
    accentBlue = Color(0xFF0284C7),
    onAccentBlue = Color(0xFFFFFFFF),
    accentBlueContainer = Color(0xFFE0F2FE),
    accentAmber = Color(0xFFD97706),
    accentAmberContainer = Color(0xFFFEF3C7),
    accentPurple = Color(0xFF7C3AED),
    dangerRed = Color(0xFFDC2626),
    onDangerRed = Color(0xFFFFFFFF),
    dangerRedContainer = Color(0xFFFEE2E2),
    isDark = false
)

val LocalGymGoColors = staticCompositionLocalOf { DarkGymGoColors }
