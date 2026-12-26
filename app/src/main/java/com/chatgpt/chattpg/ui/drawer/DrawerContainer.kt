package com.chatgpt.chattpg.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import kotlin.math.abs
import kotlin.math.sign

internal const val DrawerWidthFraction = 0.8f

/** 位移和速度都以面板宽度为单位，慢拖按距离判定，快滑跟随松手方向。 */
internal fun settleDrawer(open: Boolean, progress: Float, velocity: Float): Boolean = when {
    velocity > 1.2f -> true
    velocity < -1.2f -> false
    else -> progress > if (open) 0.55f else 0.35f
}

@Composable
fun DrawerContainer(
    drawerOpen: Boolean,
    onDrawerOpenChange: (Boolean) -> Unit,
    drawerContent: @Composable (closeDrawer: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var progress by remember { mutableFloatStateOf(if (drawerOpen) 1f else 0f) }
    val visible by remember { derivedStateOf { progress > 0f } }
    val changeOpen by rememberUpdatedState(onDrawerOpenChange)
    var dragging by remember { mutableStateOf(false) }
    var release by remember { mutableIntStateOf(0) }
    var velocity by remember { mutableFloatStateOf(0f) }

    // 即使松手后仍回到原来的开关状态，也要从当前进度收尾。
    LaunchedEffect(drawerOpen, dragging, release) {
        if (dragging) return@LaunchedEffect
        val target = if (drawerOpen) 1f else 0f
        val initialVelocity = velocity
        velocity = 0f
        if (progress != target) {
            animate(
                initialValue = progress, targetValue = target,
                initialVelocity = initialVelocity,
                animationSpec = spring(dampingRatio = 1f, stiffness = 440f, visibilityThreshold = 0.001f)
            ) { value, _ -> progress = value.coerceIn(0f, 1f) }
        }
    }

    val hostView = LocalView.current
    LaunchedEffect(drawerOpen, hostView.height) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            if (!drawerOpen) {
                val d = hostView.resources.displayMetrics.density
                val bandPx = (36f * d).toInt()
                val bandHeightPx = (180f * d).toInt()
                val h = if (hostView.height > 0) hostView.height else (780f * d).toInt()
                val cy = h / 2
                hostView.systemGestureExclusionRects = listOf(
                    android.graphics.Rect(0, (cy - bandHeightPx / 2).coerceAtLeast(0), bandPx, (cy + bandHeightPx / 2).coerceAtMost(h))
                )
            } else {
                hostView.systemGestureExclusionRects = emptyList()
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (android.os.Build.VERSION.SDK_INT >= 29) hostView.systemGestureExclusionRects = emptyList()
        }
    }

    val colors = LocalChatColors.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val widthPx = (constraints.maxWidth * DrawerWidthFraction).coerceAtLeast(1f)
        Box(
            Modifier.fillMaxSize().pointerInput(widthPx, drawerOpen) {
                val edge = 40.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!drawerOpen && progress == 0f && down.position.x > edge) return@awaitEachGesture
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    val slop = viewConfiguration.touchSlop
                    // 在子项处理点击之前接管横滑。纵向滚动和原地长按仍交给会话列表。
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.singleOrNull { it.id == down.id } ?: break
                            if (event.changes.size > 1 || change.isConsumed) break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!change.pressed) {
                                if (dragging) {
                                    val lastDelta = change.position.x - change.previousPosition.x
                                    progress = (progress + lastDelta / widthPx).coerceIn(0f, 1f)
                                    change.consume()
                                    velocity = (tracker.calculateVelocity().x / widthPx).coerceIn(-5f, 5f)
                                    changeOpen(settleDrawer(drawerOpen, progress, velocity))
                                }
                                break
                            }
                            val delta = if (dragging) {
                                change.position.x - change.previousPosition.x
                            } else {
                                val distance = change.position - down.position
                                if (abs(distance.y) > slop && abs(distance.y) >= abs(distance.x)) break
                                if (abs(distance.x) <= slop) continue
                                if (progress == 0f && distance.x < 0f) break
                                dragging = true
                                distance.x - sign(distance.x) * slop
                            }
                            change.consume()
                            progress = (progress + delta / widthPx).coerceIn(0f, 1f)
                        }
                    } finally {
                        if (dragging) {
                            dragging = false
                            release++
                        }
                    }
                }
            }
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    translationX = widthPx * progress * 0.08f
                    scaleX = 1f - progress * 0.035f
                    scaleY = scaleX
                }.then(if (drawerOpen) Modifier.clearAndSetSemantics { } else Modifier)
            ) { content() }

            if (drawerOpen || visible) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = progress
                        }
                        .background(colors.scrim)
                        .clickable(interactionSource = null, indication = null, onClickLabel = "关闭侧栏") {
                            changeOpen(false)
                        }
                )
                Box(
                    Modifier.fillMaxWidth(DrawerWidthFraction).fillMaxHeight()
                        .graphicsLayer { translationX = (progress - 1f) * size.width }
                        .clip(RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp))
                ) {
                    drawerContent { changeOpen(false) }
                }
            }
        }
        BackHandler(enabled = drawerOpen || visible) { changeOpen(false) }
    }
}
