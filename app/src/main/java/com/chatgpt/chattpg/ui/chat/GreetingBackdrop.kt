package com.chatgpt.chattpg.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.OneUiEmphasized
import com.chatgpt.chattpg.ui.theme.OneUiStandard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Two bounded, lazy textures (~2.6 MiB each) keep path tessellation off the render
// thread while the keyboard resizes the page and while tabs slide past each other.
private val nightWave by lazy { renderWave(dark = true) }
private val dayWave by lazy { renderWave(dark = false) }
@Composable
internal fun GreetingBackdrop(compact: Boolean, modifier: Modifier = Modifier) {
    val dark = LocalChatColors.current.isDark
    val artwork by produceState<ImageBitmap?>(null, dark) {
        value = withContext(Dispatchers.Default) { if (dark) nightWave else dayWave }
    }
    val image = artwork ?: return
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(780, easing = OneUiEmphasized)) }
    val emphasis by animateFloatAsState(
        if (compact) 0.28f else 1f, tween(230, easing = OneUiStandard), label = "greetingFocus"
    )
    Image(
        bitmap = image, contentDescription = null, contentScale = ContentScale.FillBounds,
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = appear.value * emphasis
            scaleX = 1.22f - 0.22f * appear.value
            scaleY = scaleX
            translationY = (1f - appear.value) * 28.dp.toPx()
        }
    )
}

private fun renderWave(dark: Boolean): ImageBitmap {
    val bitmap = ImageBitmap(720, 960)
    CanvasDrawScope().draw(
        density = Density(720f / 393f), layoutDirection = LayoutDirection.Ltr,
        canvas = Canvas(bitmap), size = Size(720f, 960f)
    ) {
        val w = size.width
        val h = size.height
        val blue = if (dark) Color(0xFF4187FF) else Color(0xFF68A6FF)
        val violet = if (dark) Color(0xFF875FFF) else Color(0xFFA694FF)
        val cyan = Color(0xFF64DAFF)
        val glow = Brush.radialGradient(
            listOf(blue.copy(alpha = 0.22f), blue.copy(alpha = 0f)),
            Offset(w * 0.2f, h * 0.66f), minOf(w, h) * 0.48f
        )
        val haze = Brush.radialGradient(
            listOf(violet.copy(alpha = 0.21f), violet.copy(alpha = 0f)),
            Offset(w * 0.93f, h * 0.55f), minOf(w, h) * 0.43f
        )
        val ribbon = Brush.horizontalGradient(
            0f to cyan.copy(alpha = 0.45f), 0.35f to blue.copy(alpha = 0.74f),
            0.7f to violet.copy(alpha = 0.62f), 1f to blue.copy(alpha = 0.56f)
        )
        fun wave(t: Float) = Path().apply {
            moveTo(-w * 0.04f, h * (0.54f + t * 0.14f))
            cubicTo(
                w * 0.33f, h * (0.82f - t * 0.09f),
                w * 0.62f, h * (0.82f + t * 0.10f),
                w * 1.04f, h * (0.39f + t * 0.21f)
            )
        }
        val bands = List(22) { wave(it / 21f) }
        val stroke = Stroke(width = 1.55.dp.toPx())
        val edge = Stroke(width = 0.7.dp.toPx())
        drawRect(glow)
        drawRect(haze)
        bands.forEachIndexed { i, path ->
            val strength = 1f - i.toFloat() / bands.size
            drawPath(path, ribbon, alpha = 0.36f * strength * strength, style = stroke)
        }
        drawPath(bands.first(), ribbon, alpha = 0.72f, style = edge)
        drawPath(bands[5], ribbon, alpha = 0.38f, style = edge)
    }
    bitmap.prepareToDraw()
    return bitmap
}
