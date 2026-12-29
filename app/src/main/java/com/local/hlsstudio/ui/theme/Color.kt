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
    val primaryAccent: Color,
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
    canvas = Color(0xFF0A0D14),
    card = Color(0xFF131822),
    cardBorder = Color(0xFF232B3A),
    elevated = Color(0xFF1B2230),
    primary = Color(0xFF6366F1),          // Indigo
    primaryAccent = Color(0xFF8B5CF6),    // Violet gradient end
    primaryContainer = Color(0xFF1E1F47),
    onPrimary = Color(0xFFFFFFFF),
    teal = Color(0xFF14B8A6),             // Teal
    tealContainer = Color(0xFF0E2F2E),
    success = Color(0xFF22C55E),          // Emerald
    successContainer = Color(0xFF0F2B1C),
    warning = Color(0xFFF59E0B),          // Amber
    warningContainer = Color(0xFF33230A),
    danger = Color(0xFFEF4444),           // Coral Red
    dangerContainer = Color(0xFF36161A),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF9AA7B8),
    textMuted = Color(0xFF64748B),
    consoleBg = Color(0xFF070A0F),
    consoleText = Color(0xFFCBD5E1),
)

val LightStudioColors = StudioColors(
    isDark = false,
    canvas = Color(0xFFF4F6FB),
    card = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE2E8F0),
    elevated = Color(0xFFEDF1F7),
    primary = Color(0xFF4F46E5),
    primaryAccent = Color(0xFF7C3AED),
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
