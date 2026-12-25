package com.local.hlsstudio.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class StudioColors(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val cardBorder: Color,
    val elevated: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val teal: Color,
    val tealContainer: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val consoleBg: Color,
    val consoleText: Color,
)

val DarkStudioColors = StudioColors(
    isDark = true,
    canvas = Color(0xFF0D1015),
    card = Color(0xFF161B22),
    cardBorder = Color(0xFF262D38),
    elevated = Color(0xFF1F2630),
    primary = Color(0xFF6366F1),          // Indigo
    primaryContainer = Color(0xFF1E1F45),
    onPrimary = Color(0xFFFFFFFF),
    teal = Color(0xFF14B8A6),             // Teal
    tealContainer = Color(0xFF0F2F2E),
    success = Color(0xFF22C55E),          // Emerald
    successContainer = Color(0xFF102A1C),
    warning = Color(0xFFF59E0B),          // Amber
    warningContainer = Color(0xFF33240B),
    danger = Color(0xFFEF4444),           // Coral Red
    dangerContainer = Color(0xFF351618),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF9AA5B4),
    textMuted = Color(0xFF647080),
    consoleBg = Color(0xFF090C10),
    consoleText = Color(0xFFCBD5E1),
)

val LightStudioColors = StudioColors(
    isDark = false,
    canvas = Color(0xFFF3F5F9),
    card = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE2E8F0),
    elevated = Color(0xFFEEF2F7),
    primary = Color(0xFF4F46E5),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimary = Color(0xFFFFFFFF),
    teal = Color(0xFF0D9488),
    tealContainer = Color(0xFFCCFBF1),
    success = Color(0xFF16A34A),
    successContainer = Color(0xFFDCFCE7),
    warning = Color(0xFFD97706),
    warningContainer = Color(0xFFFEF3C7),
    danger = Color(0xFFDC2626),
    dangerContainer = Color(0xFFFEE2E2),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    consoleBg = Color(0xFF0F172A),
    consoleText = Color(0xFFE2E8F0),
)

val LocalStudioColors = staticCompositionLocalOf { DarkStudioColors }
