package com.chatgpt.chattpg.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.chatgpt.chattpg.ui.theme.DarkChatColors
import com.chatgpt.chattpg.ui.theme.LightChatColors
import org.junit.Assert.assertTrue
import org.junit.Test

class OneUiColorsTest {
    private fun assertReadable(ink: Color, surface: Color) {
        val a = ink.luminance()
        val b = surface.luminance()
        val contrast = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
        assertTrue("$ink on $surface has contrast $contrast", contrast >= 4.5f)
    }

    @Test fun contentAndHintsRemainReadableInBothThemes() {
        for (colors in listOf(DarkChatColors, LightChatColors)) {
            for (surface in listOf(colors.background, colors.card, colors.composer, colors.drawer)) {
                assertReadable(colors.textPrimary, surface)
                assertReadable(colors.textSecondary, surface)
                assertReadable(colors.textTertiary, surface)
                assertReadable(colors.accent, surface)
            }
            assertReadable(colors.textPrimary, colors.userBubble)
            assertReadable(colors.accent, colors.selection)
            assertReadable(Color.White, colors.primaryButton)
        }
    }
}
