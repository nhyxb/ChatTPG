package com.chatgpt.chattpg.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 手势抽屉容器：左边缘滑动打开、面板/遮罩拖拽关闭、点击遮罩关闭、系统返回关闭。
 * 基于真实按下点判定边缘热区，拖拽期间同步更新 offsetPx，松手由弹簧动画收敛到开/关。
 */
@Composable
fun DrawerContainer(
    drawerOpen: Boolean,
    onDrawerOpenChange: (Boolean) -> Unit,
    drawerContent: @Composable (closeDrawer: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val drawerWidthDp: Dp = screenWidthDp.dp
    val drawerWidthPx = with(density) { drawerWidthDp.toPx() }
    val edgeWidthPx = with(density) { 40.dp.toPx() }

    var offsetPx by remember(drawerWidthPx) { mutableFloatStateOf(if (drawerOpen) drawerWidthPx else 0f) }

    LaunchedEffect(drawerOpen, drawerWidthPx) {
        val start = offsetPx.coerceIn(0f, drawerWidthPx)
        animate(
            initialValue = start,
            targetValue = if (drawerOpen) drawerWidthPx else 0f,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
        ) { value, _ -> offsetPx = value }
    }

    BackHandler(enabled = drawerOpen || offsetPx > 10f) {
        onDrawerOpenChange(false)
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

    fun Modifier.drawerDragHandler(edgeOnly: Boolean, isOpen: Boolean): Modifier =
        this.pointerInput(drawerWidthPx, edgeOnly, isOpen) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (edgeOnly && down.position.x > edgeWidthPx) return@awaitEachGesture

                val startOffset = if (isOpen) drawerWidthPx else offsetPx
                var totalDrag = 0f
                var velocity = 0f
                var lastTime = down.uptimeMillis

                val slopChange = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                    val now = change.uptimeMillis
                    val dt = (now - lastTime).coerceAtLeast(1L)
                    velocity = velocity * 0.5f + ((over - totalDrag) * 1000f / dt) * 0.5f
                    lastTime = now
                    totalDrag = over
                    offsetPx = (startOffset + totalDrag).coerceIn(0f, drawerWidthPx)
                    change.consume()
                }

                if (slopChange != null) {
                    val completed = horizontalDrag(slopChange.id) { change ->
                        val delta = change.position.x - change.previousPosition.x
                        val now = change.uptimeMillis
                        val dt = (now - lastTime).coerceAtLeast(1L)
                        velocity = velocity * 0.6f + (delta * 1000f / dt) * 0.4f
                        lastTime = now
                        totalDrag += delta
                        offsetPx = (startOffset + totalDrag).coerceIn(0f, drawerWidthPx)
                        change.consume()
                    }

                    if (!completed) {
                        onDrawerOpenChange(isOpen)
                    } else {
                        val open = when {
                            velocity > 280f -> true
                            velocity < -280f -> false
                            isOpen -> offsetPx > drawerWidthPx * 0.5f
                            else -> offsetPx > drawerWidthPx * 0.3f
                        }
                        onDrawerOpenChange(open)
                    }
                }
            }
        }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = (offsetPx / drawerWidthPx).coerceIn(0f, 1f)
                    translationX = offsetPx * 0.14f
                    scaleX = 1f - p * 0.025f
                    scaleY = 1f - p * 0.025f
                }
                .then(if (!drawerOpen) Modifier.drawerDragHandler(edgeOnly = true, isOpen = false) else Modifier)
        ) {
            content()

            val progress = (offsetPx / drawerWidthPx).coerceIn(0f, 1f)
            if (progress > 0.004f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f * progress))
                        .drawerDragHandler(edgeOnly = false, isOpen = true)
                        .pointerInput(Unit) {
                            detectTapGestures { onDrawerOpenChange(false) }
                        }
                )
            }
        }

        if (drawerOpen || offsetPx > 0.5f) {
            Box(
                modifier = Modifier
                    .width(drawerWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = offsetPx - drawerWidthPx
                    }
                    .shadow(elevation = 18.dp, clip = false)
                    .drawerDragHandler(edgeOnly = false, isOpen = true)
            ) {
                drawerContent {
                    onDrawerOpenChange(false)
                }
            }
        }
    }
}
