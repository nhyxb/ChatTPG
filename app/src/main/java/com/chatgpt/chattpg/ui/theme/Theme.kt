package com.chatgpt.chattpg.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class ChatColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val composer: Color,
    val circleButton: Color,
    val inset: Color,
    val primaryButton: Color,
    val selection: Color,
    val drawer: Color,
    val drawerSelection: Color,
    val handle: Color,
    val error: Color,
    val success: Color,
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

// oneui-design uses separate surfaces for the page, groups, inset controls and floating actions.
// Resolve both palettes here since the app theme may differ from the device's night mode.
val DarkChatColors = ChatColors(
    isDark = true,
    background = Color(0xFF05060C),
    card = Color(0xFF171717),
    composer = Color(0xFF27272A),
    circleButton = Color(0xFF252528),
    inset = Color(0xFF303033),
    primaryButton = Color(0xFF316BE1),
    selection = Color(0xFF192D50),
    drawer = Color(0xFF171717),
    drawerSelection = Color(0xFF2D2D30),
    handle = Color(0x66B2B2B2),
    error = Color(0xFFFF8989),
    success = Color(0xFF6ADBA1),
    userBubble = Color(0xFF1E355D),
    border = Color(0xFF444448),
    divider = Color(0xFF38383B),
    textPrimary = Color(0xFFFAFAFA),
    textSecondary = Color(0xFFBCBCC2),
    textTertiary = Color(0xFFA3A3A7),
    accent = Color(0xFF88B6FF),
    codeBg = Color(0xFF171719),
    codeHeader = Color(0xFF26262A),
    scrim = Color(0xB3000000)
)

val LightChatColors = ChatColors(
    isDark = false,
    background = Color(0xFFF4F0E8),
    card = Color.White,
    composer = Color.White,
    circleButton = Color.White,
    inset = Color(0xFFEEEEF2),
    primaryButton = Color(0xFF2863DA),
    selection = Color(0xFFDCE9FF),
    drawer = Color(0xFFFCFCFC),
    drawerSelection = Color(0x0D010102),
    handle = Color(0x66505050),
    error = Color(0xFFBA252B),
    success = Color(0xFF09704A),
    userBubble = Color(0xFFDDEAFF),
    border = Color(0xFFD8D8DE),
    divider = Color(0xFFE4E4E7),
    textPrimary = Color(0xFF19191B),
    textSecondary = Color(0xFF505056),
    textTertiary = Color(0xFF66666D),
    accent = Color(0xFF155ACA),
    codeBg = Color.White,
    codeHeader = Color(0xFFE7E7EE),
    scrim = Color(0x55000000)
)

private val OneUiShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

val LocalChatColors = staticCompositionLocalOf { DarkChatColors }

@Composable
fun ChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkChatColors else LightChatColors
    val colorScheme = remember(colors) {
        val base = if (darkTheme) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = colors.accent,
            onPrimary = colors.background,
            primaryContainer = colors.selection,
            onPrimaryContainer = colors.accent,
            secondary = colors.accent,
            secondaryContainer = colors.selection,
            onSecondaryContainer = colors.accent,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.card,
            surfaceContainer = colors.card,
            surfaceContainerHigh = colors.composer,
            surfaceTint = Color.Transparent,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.inset,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.border,
            outlineVariant = colors.divider,
            error = colors.error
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
        MaterialTheme(colorScheme = colorScheme, shapes = OneUiShapes, content = content)
    }
}
