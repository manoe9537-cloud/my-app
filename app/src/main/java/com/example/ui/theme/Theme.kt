package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.data.local.DarkModePreference
import com.example.data.local.ThemePresetEntity
import com.example.data.repository.ThemeRepository

@Immutable
data class VibeThemeTokens(
    val themeId: String = "mood_calm_dark",
    val themeName: String = "Calm Midnight",
    val moodKey: String = "Calm",
    val isDark: Boolean = true,
    val backgroundStart: Color = VibeMidnightBg,
    val backgroundEnd: Color = VibeMidnightEnd,
    val gradientAngleDeg: Int = 135,
    val bubbleSent: Color = VibeElectricBlue,
    val bubbleReceived: Color = Color(0xFF1E293B),
    val onBubbleSent: Color = Color.White,
    val onBubbleReceived: Color = Color(0xFFF8FAFC),
    val accent: Color = Color(0xFF60A5FA),
    val textPrimary: Color = Color(0xFFF8FAFC),
    val textSecondary: Color = Color(0xFF94A3B8),
    val navBar: Color = Color(0xFF090E1A),
    val button: Color = VibeElectricBlue,
    val onButton: Color = Color.White,
    val glassSurface: Color = Color(0x28FFFFFF),
    val glassBorder: Color = Color(0x3DFFFFFF),
    val wallpaperPattern: String = "AURORA_MIST",
)

val LocalVibeTheme = staticCompositionLocalOf { VibeThemeTokens() }

private val VibeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

fun ThemePresetEntity.toTokens(darkOverride: DarkModePreference, systemDark: Boolean): VibeThemeTokens {
    val rawBg = ThemeRepository.parseColorSafe(backgroundHex, VibeMidnightBg)
    val rawBgEnd = ThemeRepository.parseColorSafe(gradientEndHex, VibeMidnightEnd)
    val sent = ThemeRepository.parseColorSafe(bubbleSentHex, VibeElectricBlue)
    val recv = ThemeRepository.parseColorSafe(bubbleReceivedHex, Color(0xFF1E293B))
    val accent = ThemeRepository.parseColorSafe(accentHex, VibeSoftCyan)
    val nav = ThemeRepository.parseColorSafe(navBarHex, Color(0xFF090E1A))
    val btn = ThemeRepository.parseColorSafe(buttonHex, VibeElectricBlue)

    val effectiveDark = when (darkOverride) {
        DarkModePreference.DARK -> true
        DarkModePreference.LIGHT -> false
        DarkModePreference.SYSTEM -> isDark || (systemDark && isBuiltIn && moodKey == "Minimal")
    }

    // Respect dark/light mode override if user forces Light on a Dark preset or vice versa
    val bgStart = if (effectiveDark == isDark) rawBg else if (effectiveDark) Color(0xFF0B1120) else Color(0xFFF8FAFC)
    val bgEnd = if (effectiveDark == isDark) rawBgEnd else if (effectiveDark) Color(0xFF172554) else Color(0xFFE2E8F0)
    val resolvedRecv = if (effectiveDark == isDark) recv else if (effectiveDark) Color(0xFF1E293B) else Color(0xFFFFFFFF)
    val resolvedNav = if (effectiveDark == isDark) nav else if (effectiveDark) Color(0xFF090E1A) else Color(0xFFFFFFFF)

    val txtPrimary = if (effectiveDark == isDark) {
        ThemeRepository.parseColorSafe(textPrimaryHex, ThemeRepository.accessibleOnColor(bgStart))
    } else {
        ThemeRepository.accessibleOnColor(bgStart)
    }
    // Enforce contrast safety if user picked nearly matching bg/text colors
    val safePrimaryText = if (kotlin.math.abs(txtPrimary.luminance() - bgStart.luminance()) < 0.25f) {
        ThemeRepository.accessibleOnColor(bgStart)
    } else {
        txtPrimary
    }
    val safeSecondaryText = if (bgStart.luminance() > 0.45f) Color(0xFF475569) else Color(0xFF94A3B8)

    return VibeThemeTokens(
        themeId = id,
        themeName = name,
        moodKey = moodKey,
        isDark = bgStart.luminance() < 0.45f,
        backgroundStart = bgStart,
        backgroundEnd = bgEnd,
        gradientAngleDeg = gradientAngleDeg,
        bubbleSent = sent,
        bubbleReceived = resolvedRecv,
        onBubbleSent = ThemeRepository.accessibleOnColor(sent),
        onBubbleReceived = ThemeRepository.accessibleOnColor(resolvedRecv),
        accent = accent,
        textPrimary = safePrimaryText,
        textSecondary = safeSecondaryText,
        navBar = resolvedNav,
        button = btn,
        onButton = ThemeRepository.accessibleOnColor(btn),
        glassSurface = if (bgStart.luminance() < 0.45f) Color(0x1EFFFFFF) else Color(0xB8FFFFFF),
        glassBorder = if (bgStart.luminance() < 0.45f) Color(0x2EFFFFFF) else Color(0x330F172A),
        wallpaperPattern = wallpaperPattern,
    )
}

@Composable
fun VibeChatTheme(
    activePreset: ThemePresetEntity? = null,
    darkModePreference: DarkModePreference = DarkModePreference.SYSTEM,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val tokens = activePreset?.toTokens(darkModePreference, systemDark) ?: VibeThemeTokens(
        isDark = when (darkModePreference) {
            DarkModePreference.DARK -> true
            DarkModePreference.LIGHT -> false
            DarkModePreference.SYSTEM -> systemDark
        }
    )

    val colorScheme = if (tokens.isDark) {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = ThemeRepository.accessibleOnColor(tokens.accent),
            secondary = tokens.button,
            onSecondary = tokens.onButton,
            tertiary = VibeSoftCyan,
            background = tokens.backgroundStart,
            onBackground = tokens.textPrimary,
            surface = tokens.bubbleReceived,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.navBar,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.glassBorder,
            error = VibeRose,
        )
    } else {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = ThemeRepository.accessibleOnColor(tokens.accent),
            secondary = tokens.button,
            onSecondary = tokens.onButton,
            tertiary = VibeElectricBlue,
            background = tokens.backgroundStart,
            onBackground = tokens.textPrimary,
            surface = Color.White,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.navBar,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.glassBorder,
            error = VibeRose,
        )
    }

    CompositionLocalProvider(LocalVibeTheme provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VibeTypography,
            shapes = VibeShapes,
            content = content,
        )
    }
}
