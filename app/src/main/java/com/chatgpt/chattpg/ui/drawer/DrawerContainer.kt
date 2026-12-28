package com.chatgpt.chattpg.ui.drawer

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import kotlin.math.abs
import kotlin.math.sign

internal const val DrawerWidthFraction = 0.84f

/** 位移和速度都以面板宽度为单位，慢拖按距离判定，快滑跟随松手方向。 */
internal fun settleDrawer(open: Boolean, progress: Float, velocity: Float): Boolean = when {
    velocity > 1.2f -> true
    velocity < -1.2f -> false
    else -> progress > if (open) 0.55f else 0.35f
}

private data class ReleaseRequest(val targetOpen: Boolean, val velocity: Float, val fromButton: Boolean)

/**
 * 液态弹性侧边栏（Liquid Drawer）：
 * - 内容固定在展开位置，由两段三次贝塞尔曲线裁剪露出，文字图标不随边缘平移或扭曲；
 * - 顶 / 中 / 底三组独立弹簧驱动轮廓：触摸高度决定峰值位置，右拉外凸、左推内凹，
 *   松手后惯性超调到约 92% 屏宽再异步回摆稳定到 84%；
 * - 边缘叠加多层玻璃折射（柔和阴影、粉紫外泛光、青蓝内高光、白色细描边、局部流动亮斑），
 *   速度与形变越大色散越明显，静止后消退为极淡边框；
 * - 主页面原位保持不缩放，随展开度渐进模糊（≤15dp）并压暗。
 */
@Composable
fun DrawerContainer(
    drawerOpen: Boolean,
    onDrawerOpenChange: (Boolean) -> Unit,
    drawerContent: @Composable (closeDrawer: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    swipeEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val colors = LocalChatColors.current
    val changeOpen by rememberUpdatedState(onDrawerOpenChange)
    val currentOpen by rememberUpdatedState(drawerOpen)

    val physics = remember { LiquidDrawerPhysics(initialOpen = drawerOpen) }
    // 每帧物理步进只自增版本号：派生布尔值去重避免重组，真正绘制在 layer / draw 阶段读取最新状态。
    var frameTick by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var releaseRequest by remember { mutableStateOf<ReleaseRequest?>(null) }
    val anyVisible by remember {
        derivedStateOf { frameTick; drawerOpen || dragging || physics.meanProgress > 0.001f }
    }

    fun requestOpenChange(open: Boolean, velocity: Float = 0f, fromButton: Boolean = true) {
        releaseRequest = ReleaseRequest(open, velocity, fromButton)
        changeOpen(open)
        // 若 open 值本身未变（例如半途按返回键），主动推进一次保证 LaunchedEffect 重新触发收尾动画。
        frameTick++
    }

    val hostView = LocalView.current
    val constraintsScreenWidth: Float =
        if (hostView.width > 0) hostView.width.toFloat() else hostView.resources.displayMetrics.widthPixels.toFloat()

    // 弹簧动画循环：非拖动状态下把三个弹簧积分到目标状态后静止。
    LaunchedEffect(drawerOpen, releaseRequest, dragging, constraintsScreenWidth) {
        if (dragging) return@LaunchedEffect
        val drawerW = constraintsScreenWidth * DrawerWidthFraction
        val target = if (drawerOpen) 1f else 0f
        val req = releaseRequest
        when {
            req != null && req.targetOpen == drawerOpen ->
                physics.release(targetOpen = drawerOpen, releaseVelocityDrawerW = req.velocity, fromButton = req.fromButton)
            abs(physics.meanProgress - target) > 0.0005f ->
                physics.release(targetOpen = drawerOpen, releaseVelocityDrawerW = 0f, fromButton = true)
        }

        var lastTime = -1L
        while (true) {
            val now = withInfiniteAnimationFrameMillis { it }
            val dt = if (lastTime < 0L) 1f / 120f else ((now - lastTime) / 1000f).coerceIn(0.001f, 0.05f)
            lastTime = now
            physics.step(dt, drawerOpen)
            frameTick++
            if (physics.isAtRest(drawerOpen, drawerWidthPx = drawerW)) {
                physics.snapTo(drawerOpen)
                frameTick++
                break
            }
        }
    }

    LaunchedEffect(drawerOpen, hostView.height) {
        if (Build.VERSION.SDK_INT >= 29) {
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
            if (Build.VERSION.SDK_INT >= 29) hostView.systemGestureExclusionRects = emptyList()
        }
    }

    val maxBlurRadiusPx = with(LocalDensity.current) { 15.dp.toPx() }
    val density = LocalDensity.current.density
    val cornerRadiusPx = with(LocalDensity.current) { 28.dp.toPx() }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val screenWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val drawerWidthPx = screenWidthPx * DrawerWidthFraction
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        Box(
            Modifier.fillMaxSize().then(
                if (swipeEnabled) Modifier.pointerInput(screenWidthPx, drawerWidthPx, heightPx, drawerOpen) {
                val tracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // 全屏任意位置横滑均可打开/关闭侧栏：纵向位移占优时仍交给聊天列表滚动，
                    // 横向滑动超过 touchSlop 后才接管手势，纵向先超过阈值则放弃本次横滑。
                    tracker.resetTracking()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    val slop = viewConfiguration.touchSlop
                    val touchFrac = (down.position.y / heightPx).coerceIn(0.05f, 0.95f)
                    var localDragging = false
                    var anchorBase = 0f
                    var lastDragTime = down.uptimeMillis
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.singleOrNull { it.id == down.id } ?: break
                            if (event.changes.size > 1 || change.isConsumed) break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!change.pressed) {
                                if (localDragging) {
                                    val lastDx = change.position.x - change.previousPosition.x
                                    val dragEnd = (physics.mid.value + lastDx / drawerWidthPx).coerceIn(0f, 1f)
                                    change.consume()
                                    val rawV = tracker.calculateVelocity().x / drawerWidthPx
                                    val v = rawV.coerceIn(-5f, 5f)
                                    val nextOpen = settleDrawer(currentOpen, dragEnd, v)
                                    localDragging = false
                                    dragging = false
                                    requestOpenChange(nextOpen, velocity = v, fromButton = false)
                                }
                                break
                            }
                            val totalDx = change.position.x - down.position.x
                            if (!localDragging) {
                                val dy = change.position.y - down.position.y
                                if (abs(dy) > slop && abs(dy) >= abs(totalDx)) break
                                if (abs(totalDx) <= slop) continue
                                if (physics.meanProgress < 0.01f && totalDx < 0f) break
                                localDragging = true
                                anchorBase = physics.mid.value.coerceIn(0f, 1f)
                                physics.beginDrag(anchorBase, touchFrac)
                                dragging = true
                                lastDragTime = change.uptimeMillis
                            }
                            change.consume()
                            val stepDt = ((change.uptimeMillis - lastDragTime) / 1000f).coerceIn(0.004f, 0.05f)
                            lastDragTime = change.uptimeMillis
                            // 扣除 touchSlop 后的总水平位移决定拉伸进度；手指停住时 baseProgress 不变，弧形保持。
                            val effectiveDx = totalDx - sign(totalDx) * slop
                            val baseProgress = (anchorBase + effectiveDx / drawerWidthPx).coerceIn(0f, 1f)
                            val currentYFrac = (change.position.y / heightPx).coerceIn(0.05f, 0.95f)
                            val vDrawerW = (tracker.calculateVelocity().x / drawerWidthPx).coerceIn(-6f, 6f)
                            physics.updateDrag(baseProgress, currentYFrac, vDrawerW, stepDt)
                            frameTick++
                        }
                    } finally {
                        if (localDragging) {
                            localDragging = false
                            dragging = false
                            requestOpenChange(currentOpen, velocity = 0f, fromButton = false)
                        }
                    }
                }
            } else Modifier
            )
        ) {
            // 背景页：原位保持（去掉旧的缩放与平移），随展开度渐进模糊。
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        frameTick
                        if (Build.VERSION.SDK_INT >= 31) {
                            val radiusPx = (maxBlurRadiusPx * physics.meanProgress.coerceIn(0f, 1f)).coerceAtLeast(0f)
                            val dpRadius = radiusPx / density
                            renderEffect = if (dpRadius >= 0.3f) {
                                BlurEffect(radiusX = dpRadius, radiusY = dpRadius, edgeTreatment = TileMode.Clamp)
                            } else null
                        }
                    }
                    .then(if (drawerOpen) Modifier.clearAndSetSemantics { } else Modifier)
            ) { content() }

            if (drawerOpen || anyVisible) {
                // 变暗遮罩：随展开度加深，点击空白处液态收起。
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            frameTick
                            val ratio = physics.meanProgress.coerceIn(0f, 1f)
                            drawRect(
                                color = Color.Black,
                                alpha = (if (colors.isDark) 0.5f else 0.34f) * ratio
                            )
                        }
                        .clickable(interactionSource = null, indication = null, onClickLabel = "关闭侧栏") {
                            requestOpenChange(false, velocity = 0f, fromButton = true)
                        }
                )

                // 抽屉曲面层：铺满全屏再由轮廓 Path 裁剪；底色填满超调部分，内容固定在不动的 84% 宽度盒内。
                val liquidShape = remember(heightPx, drawerWidthPx, cornerRadiusPx) {
                    LiquidDrawerShape(physics, heightPx, cornerRadiusPx, drawerWidthPx) { frameTick }
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            frameTick
                            shape = liquidShape
                            clip = true
                        }
                        .drawBehind {
                            frameTick
                            val edge = physics.edge(heightPx, cornerRadiusPx, drawerWidthPx)
                            val fillPath = Path().apply {
                                physics.buildOutlinePath(this, edge, heightPx, cornerRadiusPx)
                            }
                            drawPath(fillPath, color = colors.drawer)

                            // 玻璃内侧柔光：靠近弧形边缘的一层极淡青白微光。
                            val edgePath = Path().apply {
                                physics.buildEdgePath(this, edge, heightPx, cornerRadiusPx)
                            }
                            val edgeFade = (minOf(edge.xTop, edge.xMid, edge.xBot) / (20.dp.toPx())).coerceIn(0f, 1f)
                            val glowAlpha = (if (colors.isDark) 0.10f else 0.24f) * (0.4f + 0.6f * physics.dispersion) * edgeFade
                            drawIntoCanvas { canvas ->
                                val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                    style = AndroidPaint.Style.STROKE
                                    strokeWidth = 18.dp.toPx()
                                    maskFilter = BlurMaskFilter(9.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                                    color = Color(0xFFB8EEFF).copy(alpha = glowAlpha).toArgb()
                                }
                                canvas.nativeCanvas.drawPath(edgePath.asAndroidPath(), paint)
                            }
                        }
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(DrawerWidthFraction)
                            .fillMaxHeight()
                    ) {
                        drawerContent {
                            requestOpenChange(false, velocity = 0f, fromButton = true)
                        }
                    }
                }

                // 玻璃折射描边层：位于抽屉内容之上且不被自身曲线裁剪，完整呈现外侧泛光与内侧色散。
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            frameTick
                            val edge = physics.edge(heightPx, cornerRadiusPx, drawerWidthPx)
                            if (maxOf(edge.xTop, edge.xMid, edge.xBot) <= 0.5f) return@drawBehind
                            val edgeFade = (minOf(edge.xTop, edge.xMid, edge.xBot) / (20.dp.toPx())).coerceIn(0f, 1f)
                            if (edgeFade <= 0f) return@drawBehind
                            drawLiquidGlassEdge(
                                edge = edge,
                                heightPx = heightPx,
                                cornerRadiusPx = cornerRadiusPx,
                                dispersion = physics.dispersion,
                                isDark = colors.isDark,
                                alphaScale = edgeFade
                            )
                        }
                )
            }
        }
        BackHandler(enabled = drawerOpen || anyVisible) {
            requestOpenChange(false, velocity = 0f, fromButton = true)
        }
    }
}

private class LiquidDrawerShape(
    private val physics: LiquidDrawerPhysics,
    private val heightPx: Float,
    private val cornerRadiusPx: Float,
    private val drawerWidthPx: Float,
    private val onCreateOutline: () -> Unit
) : Shape {
    private val path = Path()
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        onCreateOutline()
        val edge = physics.edge(heightPx, cornerRadiusPx, drawerWidthPx)
        physics.buildOutlinePath(path, edge, heightPx, cornerRadiusPx)
        return Outline.Generic(path)
    }
}

private fun DrawScope.drawLiquidGlassEdge(
    edge: LiquidEdge,
    heightPx: Float,
    cornerRadiusPx: Float,
    dispersion: Float,
    isDark: Boolean,
    alphaScale: Float = 1f
) {
    val r = cornerRadiusPx
    val y0 = r
    val y1 = edge.touchY.coerceIn(y0 + 1f, heightPx - r - 1f)
    val y2 = heightPx - r
    val h1 = (y1 - y0).coerceAtLeast(1f)
    val h2 = (y2 - y1).coerceAtLeast(1f)
    val k = 0.44f

    val path = Path().apply {
        moveTo(edge.xTop - r, 0f)
        quadraticBezierTo(edge.xTop, 0f, edge.xTop, y0)
        cubicTo(edge.xTop, y0 + h1 * k, edge.xMid, y1 - h1 * k, edge.xMid, y1)
        cubicTo(edge.xMid, y1 + h2 * k, edge.xBot, y2 - h2 * k, edge.xBot, y2)
        quadraticBezierTo(edge.xBot, heightPx, edge.xBot - r, heightPx)
    }
    val androidPath = path.asAndroidPath()
    val d = dispersion

    // 1. 柔和扩散阴影
    drawIntoCanvas { canvas ->
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeWidth = 12.dp.toPx()
            maskFilter = BlurMaskFilter(9.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
            color = Color.Black.copy(alpha = (if (isDark) 0.55f else 0.25f) * alphaScale).toArgb()
        }
        canvas.nativeCanvas.save()
        canvas.nativeCanvas.translate(4.dp.toPx(), 0f)
        canvas.nativeCanvas.drawPath(androidPath, paint)
        canvas.nativeCanvas.restore()
    }

    // 2. 粉紫色外侧泛光（向外偏移，运动越快越宽越亮）
    drawIntoCanvas { canvas ->
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeWidth = (2.2f + 4.5f * d).dp.toPx()
            maskFilter = BlurMaskFilter((1.6f + 3.2f * d).dp.toPx(), BlurMaskFilter.Blur.NORMAL)
            color = Color(0xFFFF7AD9).copy(alpha = (0.10f + 0.62f * d) * (if (isDark) 1f else 0.7f) * alphaScale).toArgb()
        }
        canvas.nativeCanvas.save()
        canvas.nativeCanvas.translate((1.6f + 5.5f * d).dp.toPx(), 0f)
        canvas.nativeCanvas.drawPath(androidPath, paint)
        canvas.nativeCanvas.restore()
    }

    // 3. 青蓝色内侧折射高光（向内偏移，与粉色形成左右分离的色散）
    drawIntoCanvas { canvas ->
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeWidth = (2f + 4f * d).dp.toPx()
            maskFilter = BlurMaskFilter((1.4f + 2.8f * d).dp.toPx(), BlurMaskFilter.Blur.NORMAL)
            color = Color(0xFF64F2FF).copy(alpha = (0.16f + 0.68f * d) * (if (isDark) 1f else 0.7f) * alphaScale).toArgb()
        }
        canvas.nativeCanvas.save()
        canvas.nativeCanvas.translate(-(1.4f + 5f * d).dp.toPx(), 0f)
        canvas.nativeCanvas.drawPath(androidPath, paint)
        canvas.nativeCanvas.restore()
    }

    // 4. 半透明白色细描边
    drawPath(
        path = path,
        color = Color.White.copy(alpha = (0.34f + 0.45f * d).coerceAtMost(0.92f) * (if (isDark) 1f else 0.8f) * alphaScale),
        style = Stroke(width = 1.1.dp.toPx() + 0.7.dp.toPx() * d, cap = StrokeCap.Round)
    )

    // 5. 局部流动高光：触摸高度附近的一段弧线叠加亮斑
    val arcSpan = (heightPx * 0.34f).coerceAtLeast(120f)
    val arcStart = (edge.touchY - arcSpan * 0.5f).coerceIn(r, (heightPx - r - arcSpan).coerceAtLeast(r))
    drawIntoCanvas { canvas ->
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeWidth = 2.dp.toPx()
            maskFilter = BlurMaskFilter(1.5.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
            color = Color.White.copy(alpha = (0.22f + 0.55f * d) * (if (isDark) 1f else 0.6f) * alphaScale).toArgb()
        }
        canvas.nativeCanvas.save()
        canvas.nativeCanvas.clipRect(0f, arcStart, size.width, arcStart + arcSpan)
        canvas.nativeCanvas.drawPath(androidPath, paint)
        canvas.nativeCanvas.restore()
    }
}
