package com.chatgpt.chattpg.ui

import com.chatgpt.chattpg.ui.drawer.DrawerWidthFraction
import com.chatgpt.chattpg.ui.drawer.LiquidDrawerPhysics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidDrawerPhysicsTest {
    private val screenWidthPx = 1080f
    private val drawerWidthPx = screenWidthPx * DrawerWidthFraction
    private val heightPx = 2160f
    private val cornerPx = 72f

    private fun runFor(p: LiquidDrawerPhysics, seconds: Float, open: Boolean, onFrame: ((Float) -> Unit)? = null) {
        val steps = (seconds * 120).toInt()
        for (i in 0 until steps) {
            p.step(1f / 120f, open)
            onFrame?.invoke(i / 120f)
        }
    }

    @Test
    fun buttonOpenOvershootsAndSettlesToFullWidth() {
        val p = LiquidDrawerPhysics(initialOpen = false)
        p.release(targetOpen = true, releaseVelocityDrawerW = 0f, fromButton = true)
        var peakMidScreen = 0f
        var maxAsyncPx = 0f
        var dispersionPeak = 0f
        var settleTime = -1f
        runFor(p, 1.5f, true) { t ->
            peakMidScreen = maxOf(peakMidScreen, p.mid.value * DrawerWidthFraction)
            maxAsyncPx = maxOf(maxAsyncPx, kotlin.math.abs(p.mid.value - p.top.value) * drawerWidthPx)
            dispersionPeak = maxOf(dispersionPeak, p.dispersion)
            if (settleTime < 0f && t > 0.1f && p.isAtRest(true, drawerWidthPx)) settleTime = t
        }
        assertTrue("按钮展开超调应达到屏宽 90% 以上，实际 $peakMidScreen", peakMidScreen in 0.90f..0.98f)
        assertTrue("松手后应有明显的上下端不同步摆动，实际 $maxAsyncPx px", maxAsyncPx > 18f)
        assertTrue("快速展开应有明显色散高光", dispersionPeak > 0.5f)
        assertTrue("应在 0.6~1.0s 内稳定，实际 $settleTime", settleTime in 0.55f..1.0f)
        assertEquals(1f, p.top.value, 0.002f)
        assertEquals(1f, p.mid.value, 0.002f)
        assertEquals(1f, p.bot.value, 0.002f)
        assertTrue("静止后色散应消退", p.dispersion < 0.02f)
    }

    @Test
    fun closeCurvesInwardBeforeSettling() {
        val p = LiquidDrawerPhysics(initialOpen = true)
        p.release(targetOpen = false, releaseVelocityDrawerW = 0f, fromButton = true)
        var minCurvature = 0f
        runFor(p, 0.4f, false) {
            val curvature = p.mid.value - (p.top.value + p.bot.value) * 0.5f
            minCurvature = minOf(minCurvature, curvature)
        }
        assertTrue("收起过程中中间应比两端收回更多（内凹），实际曲率 $minCurvature", minCurvature < -0.02f)
        runFor(p, 1f, false)
        assertTrue(p.isAtRest(false, drawerWidthPx))
        assertEquals(0f, p.meanProgress, 1e-4f)
    }

    @Test
    fun closingNeverReboundsBackIntoScreen() {
        val p = LiquidDrawerPhysics(initialOpen = true)
        p.beginDrag(1f, 0.5f)
        p.updateDrag(0.7f, 0.5f, velocityDrawerW = -4f, dt = 0.016f)
        p.release(targetOpen = false, releaseVelocityDrawerW = -4f, fromButton = false)
        // 一旦某点首次到达 0（屏幕左缘），之后任何帧都不能再回到大于 0 的位置（防止左缘亮边回弹闪烁）。
        var topDocked = false
        var midDocked = false
        var botDocked = false
        repeat(240) {
            p.step(1f / 120f, false)
            if (!topDocked && p.top.value == 0f) topDocked = true
            if (!midDocked && p.mid.value == 0f) midDocked = true
            if (!botDocked && p.bot.value == 0f) botDocked = true
            if (topDocked) assertEquals(0f, p.top.value, 0f)
            if (midDocked) assertEquals(0f, p.mid.value, 0f)
            if (botDocked) assertEquals(0f, p.bot.value, 0f)
            assertTrue(p.top.value >= 0f && p.mid.value >= 0f && p.bot.value >= 0f)
        }
        assertTrue(topDocked && midDocked && botDocked)
        assertEquals(0f, p.dispersion, 0f)
    }

    @Test
    fun touchHeightControlsBulgePositionAndHoldingKeepsShape() {
        val pTop = LiquidDrawerPhysics(initialOpen = false)
        pTop.beginDrag(0f, yFraction = 0.25f)
        pTop.updateDrag(0.5f, yFraction = 0.25f, velocityDrawerW = 0f, dt = 0.016f)

        val pBottom = LiquidDrawerPhysics(initialOpen = false)
        pBottom.beginDrag(0f, yFraction = 0.75f)
        pBottom.updateDrag(0.5f, yFraction = 0.75f, velocityDrawerW = 0f, dt = 0.016f)

        // 中点 y 坐标跟随手指高度变化。
        assertTrue(pTop.edge(heightPx, cornerPx, drawerWidthPx).touchY < pBottom.edge(heightPx, cornerPx, drawerWidthPx).touchY)
        // 在触摸点上方凸出更明显。
        assertTrue(pTop.top.value > pBottom.top.value)
        assertTrue(pBottom.bot.value > pTop.bot.value)

        // 手指停住（速度为 0）后重复更新，形状保持稳定。
        val holdMid = pTop.mid.value
        val holdTop = pTop.top.value
        repeat(30) { pTop.updateDrag(0.5f, yFraction = 0.25f, velocityDrawerW = 0f, dt = 0.016f) }
        assertEquals(holdMid, pTop.mid.value, 0.005f)
        assertEquals(holdTop, pTop.top.value, 0.005f)
    }

    @Test
    fun closingDragPushesEdgeInward() {
        val p = LiquidDrawerPhysics(initialOpen = true)
        p.beginDrag(1f, yFraction = 0.5f)
        p.updateDrag(0.7f, yFraction = 0.5f, velocityDrawerW = -2f, dt = 0.016f)
        assertTrue("向左推时中部应比上下两端更靠左（内凹）", p.mid.value < p.top.value && p.mid.value < p.bot.value)
    }

    @Test
    fun springStaysFiniteAtLowFrameRatesAndLargeVelocities() {
        val p = LiquidDrawerPhysics(initialOpen = false)
        p.beginDrag(0f, 0.5f)
        p.updateDrag(0.9f, 0.5f, velocityDrawerW = 20f, dt = 0.016f)
        p.release(targetOpen = true, releaseVelocityDrawerW = 5f, fromButton = false)
        repeat(200) { p.step(0.05f, true) }
        for (v in listOf(p.top.value, p.mid.value, p.bot.value, p.top.velocity, p.mid.velocity, p.bot.velocity, p.dispersion)) {
            assertTrue(v.isFinite())
        }
        assertTrue(p.top.value >= -0.05f && p.mid.value >= -0.05f && p.bot.value >= -0.05f)
        assertTrue(p.top.value < 1.2f && p.mid.value < 1.3f)
    }
}
