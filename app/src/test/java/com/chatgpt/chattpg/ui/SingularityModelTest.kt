package com.chatgpt.chattpg.ui

import com.chatgpt.chattpg.ui.singularity.SingularityModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SingularityModelTest {
    @Test fun startsAtThemeTargetWithParticleField() {
        val dark = SingularityModel(initialDark = true, random = Random(1))
        assertEquals(1f, dark.target)
        assertEquals(1f, dark.progress)
        assertEquals(1f, dark.darkness)
        assertEquals(SingularityModel.MAX_PARTICLES, dark.particles.size)

        val light = SingularityModel(initialDark = false, random = Random(1))
        assertEquals(0f, light.target)
        assertEquals(0f, light.progress)
        assertEquals(0f, light.darkness)
    }

    @Test fun togglingToLightEruptsOutwardThenSettles() {
        val model = SingularityModel(initialDark = true, random = Random(2))
        model.setTarget(0f)
        assertEquals(0f, model.target)
        assertTrue(model.whiteFlash > 0.99f)
        assertEquals(1, model.shockwaves.size)
        assertTrue(model.particles.all { it.radialVel > 0f })
        assertTrue(model.particles.all { !it.hasPrev })

        repeat(240) { model.step(0.016f) }
        assertEquals(0f, model.progress, 0.0005f)
        assertEquals(0f, model.darkness, 0.01f)
        assertTrue(model.whiteFlash < 0.01f)
        assertTrue(model.shockwaves.isEmpty())
    }

    @Test fun togglingToDarkCollapsesParticlesThenSettles() {
        val model = SingularityModel(initialDark = false, random = Random(3))
        model.setTarget(1f)
        assertEquals(1f, model.target)
        assertTrue(model.eclipseFlash > 0.99f)
        assertEquals(1, model.shockwaves.size)
        assertTrue(model.particles.all { it.radialVel < 0f })
        assertTrue(model.particles.all { !it.hasPrev })

        repeat(300) { model.step(0.016f) }
        assertEquals(1f, model.progress, 0.0005f)
        assertEquals(1f, model.darkness, 0.01f)
        assertTrue(model.eclipseFlash < 0.01f)
        assertTrue(model.shockwaves.isEmpty())
    }

    @Test fun sameTargetDoesNotTriggerVortexAndInstantSwitchSnaps() {
        val model = SingularityModel(initialDark = true, random = Random(4))
        model.setTarget(1f)
        assertEquals(0f, model.eclipseFlash)
        assertTrue(model.shockwaves.isEmpty())

        model.setTarget(0f, animate = false)
        assertEquals(0f, model.target)
        assertEquals(0f, model.progress)
        assertEquals(0f, model.darkness)
        assertEquals(0f, model.whiteFlash)
        assertTrue(model.shockwaves.isEmpty())
    }

    @Test fun resizeMovesBurstOriginToViewportCenter() {
        val model = SingularityModel(initialDark = true, random = Random(5))
        model.resize(800f, 1600f)
        assertEquals(400f, model.burstX, 0.01f)
        assertEquals(1600f * 0.42f, model.burstY, 0.01f)
        assertEquals(SingularityModel.MAX_PARTICLES, model.particles.size)
    }

    @Test fun tapTogglesTargetAndNotifies() {
        val model = SingularityModel(initialDark = true, random = Random(6))
        model.touchSlopPx = 12f
        model.beginDrag(200f, 160f)
        val darkAfterTap = model.endDrag()
        assertFalse(darkAfterTap)
        assertEquals(0f, model.target)
        assertEquals(1f, model.whiteFlash, 0.01f)

        model.beginDrag(100f, 160f)
        assertTrue(model.endDrag())
        assertEquals(1f, model.target)
    }

    @Test fun halfwayDragSnapsBackWithoutChangingTheme() {
        val model = SingularityModel(initialDark = true, random = Random(7))
        model.touchSlopPx = 12f
        // progress=1 时黑洞在轨道右侧，向左拖 100px（不足行程一半以上）应回弹到原位
        model.beginDrag(300f, 160f)
        model.updateDrag(200f) // dx = -100 => raw = 1 - 100/160 = 0.375 < 0.52
        val dark = model.endDrag()
        assertFalse(dark)
        assertEquals(0f, model.target)
        // 模拟松手后弹簧拉回 0
        repeat(240) { model.step(0.016f) }
        assertEquals(0f, model.progress, 0.0005f)
    }

    @Test fun dragPastThresholdCommitsAndRubberBandsPastEnds() {
        val model = SingularityModel(initialDark = true, random = Random(8))
        model.touchSlopPx = 12f
        model.beginDrag(200f, 100f)
        model.updateDrag(20f) // 向左拖过阈值：raw = 1 - 1.8 = -0.8，橡皮筋后 = -0.08
        assertEquals(-0.08f, model.progress, 0.0001f)
        assertFalse(model.endDrag()) // 拖向左侧白洞，提交为浅色
        assertEquals(0f, model.target)
    }
}
