package com.chatgpt.chattpg.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Port of CachedInterpolatorFactory and oui_des_interpolator_22_25_0_100 in oneui-design.
internal val OneUiEmphasized = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)
internal val OneUiStandard = CubicBezierEasing(0.33f, 0f, 0.4f, 1f)

private const val RevealMillis = 340

/** A whole group of staggered items uses one frame clock, read only in the layer. */
@Composable
internal fun rememberRevealTimeline(lastDelay: Int): State<Float> {
    val elapsed = remember(lastDelay) { Animatable(0f) }
    LaunchedEffect(elapsed) {
        val duration = RevealMillis + lastDelay
        elapsed.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
    }
    return elapsed.asState()
}

@Composable
internal fun Modifier.reveal(
    delay: Int = 0,
    lift: Dp = 12.dp,
    timeline: State<Float> = rememberRevealTimeline(delay)
): Modifier = graphicsLayer {
    val fraction = ((timeline.value - delay) / RevealMillis).coerceIn(0f, 1f)
    val remaining = 1f - OneUiEmphasized.transform(fraction)
    alpha = 1f - remaining * 0.85f
    translationY = lift.toPx() * remaining
    scaleX = 1f - 0.045f * remaining
    scaleY = scaleX
}
