package com.chatgpt.chattpg.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat

data class ChatColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val composer: Color,
    val circleButton: Color,
    val userBubble: Color,
    val border: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val codeBg: Color,
    val codeHeader: Color,
    val scrim: Color
)

val DarkChatColors = ChatColors(
    isDark = true,
    background = Color(0xFF000000),
    card = Color(0xFF262628),
    composer = Color(0xFF2C2C2E),
    circleButton = Color(0xFF2A2A2C),
    userBubble = Color(0xFF2F2F31),
    border = Color(0xFF3B3B3E),
    divider = Color(0xFF3A3A3D),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB2B2B4),
    textTertiary = Color(0xFF8A8A8E),
    accent = Color(0xFF0A9DF5),
    codeBg = Color(0xFF141416),
    codeHeader = Color(0xFF202023),
    scrim = Color(0xB3000000)
)

val LightChatColors = ChatColors(
    isDark = false,
    background = Color(0xFFFFFFFF),
    card = Color(0xFFF2F2F4),
    composer = Color(0xFFF4F4F5),
    circleButton = Color(0xFFF0F0F2),
    userBubble = Color(0xFFECECEE),
    border = Color(0xFFE0E0E4),
    divider = Color(0xFFE2E2E6),
    textPrimary = Color(0xFF0D0D0D),
    textSecondary = Color(0xFF5D5D62),
    textTertiary = Color(0xFF8A8A90),
    accent = Color(0xFF0A8CEB),
    codeBg = Color(0xFFF7F7F9),
    codeHeader = Color(0xFFEDEDF0),
    scrim = Color(0x66000000)
)

val LocalChatColors = staticCompositionLocalOf { DarkChatColors }

@Composable
fun ChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkChatColors else LightChatColors
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.textPrimary,
            onPrimary = colors.background,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.card,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.composer,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.border,
            error = Color(0xFFFF6B6B)
        )
    } else {
        lightColorScheme(
            primary = colors.textPrimary,
            onPrimary = colors.background,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.card,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.composer,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.border,
            error = Color(0xFFD32F2F)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * fontScale).coerceIn(0.8f, 1.35f)
    )

    CompositionLocalProvider(
        LocalChatColors provides colors,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}
