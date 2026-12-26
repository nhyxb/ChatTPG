package com.chatgpt.chattpg.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.OneUiStandard
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

// A null source lets clickable allocate the interaction stream and animation only on first use.
@Composable
fun Modifier.pressBounce(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    onClick: () -> Unit
): Modifier {
    val haptics = LocalHapticFeedback.current
    return clickable(
        interactionSource = null,
        indication = if (pressedScale == 1f) null else PressBounce(pressedScale),
        enabled = enabled
    ) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

private data class PressBounce(val pressedScale: Float) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        BounceNode(interactionSource, pressedScale)
}

private class BounceNode(
    private val source: InteractionSource,
    private val pressedScale: Float
) : Modifier.Node(), DrawModifierNode {
    private val zoom = Animatable(1f)

    override fun onAttach() {
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            zoom.snapTo(1f)
            source.interactions.collect { event ->
                // A scrollable may emit both events in one frame. Finish the short press first.
                when (event) {
                    is PressInteraction.Press -> zoom.animateTo(pressedScale, tween(85, easing = OneUiStandard))
                    is PressInteraction.Release, is PressInteraction.Cancel -> launch(start = CoroutineStart.UNDISPATCHED) {
                        zoom.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 520f))
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        scale(zoom.value) { this@draw.drawContent() }
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp,
    iconSize: Dp = 26.dp,
    tint: Color = LocalChatColors.current.textPrimary,
    backgroundColor: Color = LocalChatColors.current.circleButton,
    shape: Shape = CircleShape
) {
    Box(
        modifier = modifier
            .size(size)
            .pressBounce(onClick = onClick)
            .clip(shape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun ShimmerText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    baseColor: Color = LocalChatColors.current.textTertiary
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerProgress"
    )
    val brush = Brush.linearGradient(
        colors = listOf(baseColor.copy(alpha = 0.55f), LocalChatColors.current.accent, baseColor.copy(alpha = 0.55f)),
        start = Offset((progress - 0.5f) * 520f, 0f),
        end = Offset(progress * 520f, 40f)
    )
    Text(
        text = text,
        modifier = modifier,
        fontSize = fontSize,
        fontWeight = FontWeight.Medium,
        style = androidx.compose.ui.text.TextStyle(brush = brush)
    )
}
