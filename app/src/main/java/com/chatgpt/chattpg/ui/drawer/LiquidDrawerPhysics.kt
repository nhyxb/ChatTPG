package com.chatgpt.chattpg.ui.drawer

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 液态弹性侧边栏的纯 Kotlin 物理与轮廓几何。
 *
 * 横向位置与速度均以「展开后的抽屉宽度」为单位（抽屉宽 ≈ 屏宽 84%，满开静止在 1.0，
 * 屏幕满宽约为 1.19）。顶 / 中 / 底三个独立弹簧分别控制右边缘的上端、触摸高度中点、下端。
 */
internal data class Spring1D(
    var value: Float = 0f,
    var velocity: Float = 0f
) {
    /** 欠阻尼弹簧的解析解步进（子步长积分，掉帧时数值依然稳定）。 */
    fun step(target: Float, dt: Float, stiffness: Float, dampingRatio: Float) {
        if (dt <= 0f) return
        var remaining = min(dt, 0.08f)
        val omega = sqrt(stiffness)
        val zeta = dampingRatio.coerceIn(0.05f, 0.999f)
        val wd = omega * sqrt(1f - zeta * zeta)
        while (remaining > 1e-6f) {
            val h = min(remaining, 1f / 120f)
            remaining -= h
            val x0 = value - target
            val v0 = velocity
            val e = exp((-zeta * omega * h).toDouble()).toFloat()
            val cosT = cos((wd * h).toDouble()).toFloat()
            val sinT = sin((wd * h).toDouble()).toFloat()
            value = target + e * (x0 * cosT + (v0 + zeta * omega * x0) / wd * sinT)
            velocity = e * (v0 * cosT - (zeta * omega * v0 + x0 * omega * omega) / wd * sinT)
        }
    }
}

/** 三段轮廓几何：顶/中/底右边缘 x（px），以及中点 y（px，即弧线峰值位置）。 */
internal data class LiquidEdge(
    val xTop: Float,
    val xMid: Float,
    val xBot: Float,
    val touchY: Float
)

internal class LiquidDrawerPhysics(
    initialOpen: Boolean,
    private val stiffnessTop: Float = 410f,
    private val stiffnessMid: Float = 370f,
    private val stiffnessBot: Float = 325f
) {
    private val initial = if (initialOpen) 1f else 0f
    val top = Spring1D(initial, 0f)
    val mid = Spring1D(initial, 0f)
    val bot = Spring1D(initial, 0f)

    /** 手指触摸的归一化高度（0 顶 1 底），平滑跟随避免抖动。 */
    var touchYFraction: Float = 0.5f
        private set

    /** 色散强度 0..1：拖动速度越快、曲线形变越大越明显，静止时缓慢消退。 */
    var dispersion: Float = 0f
        private set

    private var anchorProgress: Float = initial
    private var dragVelocity: Float = 0f

    fun beginDrag(currentProgress: Float, yFraction: Float) {
        anchorProgress = currentProgress.coerceIn(-0.15f, 1.15f)
        touchYFraction = yFraction.coerceIn(0.06f, 0.94f)
        dragVelocity = 0f
    }

    /**
     * 手指拖动中更新目标形状。
     * 中点贴着触摸高度，两端按到触摸点的距离衰减位移：右拉呈「)」外凸、左推呈「(」内凹；
     * 手指停住后速度项衰减，弯曲形状保持不变。
     */
    fun updateDrag(baseProgress: Float, yFraction: Float, velocityDrawerW: Float, dt: Float) {
        val blend = 1f - exp(-dt / 0.035f)
        touchYFraction += (yFraction.coerceIn(0.06f, 0.94f) - touchYFraction) * blend
        dragVelocity += (velocityDrawerW - dragVelocity) * (1f - exp(-dt / 0.04f))

        val base = baseProgress.coerceIn(-0.12f, 1.32f)
        val delta = base - anchorProgress
        val ty = touchYFraction

        // 距触摸点越远，跟随手指移动的比例越低。
        val topFollow = (1f - 0.62f * (ty * 2f).coerceAtMost(1f)).coerceIn(0.30f, 1f)
        val botFollow = (1f - 0.62f * ((1f - ty) * 2f).coerceAtMost(1f)).coerceIn(0.30f, 1f)

        // 拉伸惯性：快速划动时中点略微领先手指，松手即化作回弹。
        val stretch = (dragVelocity * 0.022f).coerceIn(-0.14f, 0.16f)

        top.value = (anchorProgress + delta * topFollow + stretch * 0.35f).coerceIn(-0.12f, 1.34f)
        mid.value = (base + stretch).coerceIn(-0.12f, 1.34f)
        bot.value = (anchorProgress + delta * botFollow + stretch * 0.35f).coerceIn(-0.12f, 1.34f)

        val targetVel = (dragVelocity * 0.5f).coerceIn(-6f, 6f)
        top.velocity = targetVel * topFollow
        mid.velocity = targetVel
        bot.velocity = targetVel * botFollow
    }

    /** 非拖动状态下（按钮、返回键、点遮罩、菜单项关闭）启动液态展开/收起。 */
    fun animateTo(targetOpen: Boolean, fromButton: Boolean = true) {
        release(targetOpen, releaseVelocityDrawerW = 0f, fromButton = fromButton)
    }

    /**
     * 松手（或外部命令）进入弹簧吸附阶段。
     * [releaseVelocityDrawerW] 为松手速度（单位：抽屉宽 / 秒，正值向右）。
     */
    fun release(targetOpen: Boolean, releaseVelocityDrawerW: Float, fromButton: Boolean) {
        val v = releaseVelocityDrawerW.coerceIn(-5f, 5f)
        if (targetOpen) {
            val extra = if (fromButton) 0.5f else 0.6f
            mid.velocity = (max(v, 0f) * 0.65f + extra).coerceIn(0f, 4.5f)
            top.velocity = (max(top.velocity, v * 0.5f).coerceAtLeast(0f) * 0.5f + extra * 0.8f).coerceIn(0f, 4f)
            bot.velocity = (max(bot.velocity, v * 0.5f).coerceAtLeast(0f) * 0.5f + extra * 0.4f).coerceIn(0f, 4f)
        } else {
            // 收起时中点冲量明显大于两端：先让中部快速退回形成「(」内凹，再由两端回弹追上。
            val extraMid = if (fromButton) -1.5f else -1.2f
            val extraEnd = if (fromButton) -0.18f else -0.25f
            mid.velocity = (min(v, 0f) * 0.7f + extraMid).coerceIn(-4.5f, 0f)
            top.velocity = (min(top.velocity, v * 0.5f).coerceAtMost(0f) * 0.4f + extraEnd).coerceIn(-4f, 0f)
            bot.velocity = (min(bot.velocity, v * 0.5f).coerceAtMost(0f) * 0.4f + extraEnd).coerceIn(-4f, 0f)
        }
        // 把当前内外曲率差转化为上下端的反向摆动，产生不同步的果冻抖动。
        val deform = mid.value - (top.value + bot.value) * 0.5f
        top.velocity -= deform * 1.4f
        bot.velocity -= deform * 1.2f
    }

    fun step(dt: Float, targetOpen: Boolean) {
        val target = if (targetOpen) 1f else 0f
        val h = dt.coerceIn(0f, 0.05f)
        top.step(target, h, stiffness = stiffnessTop, dampingRatio = 0.58f)
        mid.step(target, h, stiffness = stiffnessMid, dampingRatio = 0.55f)
        bot.step(target, h, stiffness = stiffnessBot, dampingRatio = 0.52f)

        if (targetOpen) {
            // 展开允许向内回弹，但不允许弹进左边界以外太多。
            top.value = max(top.value, -0.04f)
            mid.value = max(mid.value, -0.04f)
            bot.value = max(bot.value, -0.04f)
        } else {
            // 收回一旦越过屏幕左缘立即停靠在 0：不再向屏幕内回摆，避免左缘亮边闪烁。
            if (top.value <= 0f) { top.value = 0f; top.velocity = 0f }
            if (mid.value <= 0f) { mid.value = 0f; mid.velocity = 0f }
            if (bot.value <= 0f) { bot.value = 0f; bot.velocity = 0f }
            if (top.value == 0f && mid.value == 0f && bot.value == 0f) {
                dispersion = 0f
                return
            }
        }

        val avgVelocity = (abs(top.velocity) + abs(mid.velocity) + abs(bot.velocity)) / 3f
        val deform = abs(mid.value - (top.value + bot.value) * 0.5f)
        val dispersionTarget = (avgVelocity * 0.17f + deform * 0.95f).coerceIn(0f, 1f)
        // 快速起辉、缓慢消退（静止时约 300ms 时间常数）。
        val tau = if (dispersionTarget > dispersion) 0.04f else 0.30f
        dispersion += (dispersionTarget - dispersion) * (1f - exp(-h / tau))
        if (dispersion < 0.002f) dispersion = 0f
    }

    fun isAtRest(targetOpen: Boolean, drawerWidthPx: Float): Boolean {
        val target = if (targetOpen) 1f else 0f
        val width = drawerWidthPx.coerceAtLeast(1f)
        val maxDeltaPx = max(
            abs(top.value - target),
            max(abs(mid.value - target), abs(bot.value - target))
        ) * width
        val maxVelPx = max(abs(top.velocity), max(abs(mid.velocity), abs(bot.velocity))) * width
        return maxDeltaPx < 1.5f && maxVelPx < 15f
    }

    fun snapTo(targetOpen: Boolean) {
        val target = if (targetOpen) 1f else 0f
        top.value = target; top.velocity = 0f
        mid.value = target; mid.velocity = 0f
        bot.value = target; bot.velocity = 0f
        dispersion = 0f
    }

    /** 平均展开度，用于背景模糊、遮罩和可见性判断。 */
    val meanProgress: Float
        get() = ((top.value + mid.value + bot.value) / 3f).coerceIn(0f, 1.2f)

    fun edge(heightPx: Float, cornerRadiusPx: Float, drawerWidthPx: Float): LiquidEdge {
        val topY = cornerRadiusPx
        val bottomY = (heightPx - cornerRadiusPx).coerceAtLeast(topY + 1f)
        val ty = touchYFraction.coerceIn(0.06f, 0.94f)
        return LiquidEdge(
            xTop = top.value * drawerWidthPx,
            xMid = mid.value * drawerWidthPx,
            xBot = bot.value * drawerWidthPx,
            touchY = topY + (bottomY - topY) * ty
        )
    }

    /**
     * 生成闭合轮廓：左侧为直线，右侧从 (xTop, 0) 经 touchY 到 (xBot, height)，
     * 两段三次贝塞尔在 touchY 处切线连续，顶/底带圆角过渡。返回顶层路径填充与描边共用。
     */
    fun buildOutlinePath(path: androidx.compose.ui.graphics.Path, edge: LiquidEdge, heightPx: Float, cornerRadiusPx: Float) {
        val r = cornerRadiusPx
        val y0 = r
        val y1 = edge.touchY.coerceIn(y0 + 1f, heightPx - r - 1f)
        val y2 = heightPx - r
        val h1 = (y1 - y0).coerceAtLeast(1f)
        val h2 = (y2 - y1).coerceAtLeast(1f)
        val k = 0.44f

        path.reset()
        path.moveTo(0f, 0f)
        path.lineTo(edge.xTop - r, 0f)
        path.quadraticBezierTo(edge.xTop, 0f, edge.xTop, y0)
        path.cubicTo(
            edge.xTop, y0 + h1 * k,
            edge.xMid, y1 - h1 * k,
            edge.xMid, y1
        )
        path.cubicTo(
            edge.xMid, y1 + h2 * k,
            edge.xBot, y2 - h2 * k,
            edge.xBot, y2
        )
        path.quadraticBezierTo(edge.xBot, heightPx, edge.xBot - r, heightPx)
        path.lineTo(0f, heightPx)
        path.close()
    }

    /** 只含右侧曲线的开放路径，用于多层玻璃高光与描边（不画上下两条横边）。 */
    fun buildEdgePath(path: androidx.compose.ui.graphics.Path, edge: LiquidEdge, heightPx: Float, cornerRadiusPx: Float) {
        val r = cornerRadiusPx
        val y0 = r
        val y1 = edge.touchY.coerceIn(y0 + 1f, heightPx - r - 1f)
        val y2 = heightPx - r
        val h1 = (y1 - y0).coerceAtLeast(1f)
        val h2 = (y2 - y1).coerceAtLeast(1f)
        val k = 0.44f

        path.reset()
        path.moveTo(edge.xTop - r, 0f)
        path.quadraticBezierTo(edge.xTop, 0f, edge.xTop, y0)
        path.cubicTo(
            edge.xTop, y0 + h1 * k,
            edge.xMid, y1 - h1 * k,
            edge.xMid, y1
        )
        path.cubicTo(
            edge.xMid, y1 + h2 * k,
            edge.xBot, y2 - h2 * k,
            edge.xBot, y2
        )
        path.quadraticBezierTo(edge.xBot, heightPx, edge.xBot - r, heightPx)
    }
}
