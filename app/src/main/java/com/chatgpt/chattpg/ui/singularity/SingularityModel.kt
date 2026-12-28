package com.chatgpt.chattpg.ui.singularity

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.random.Random

/**
 * 黑洞 × 白洞奇点背景、拖拽物理与涡旋粒子的运动模型（纯 Kotlin，可在 JVM 单元测试中验证）。
 * 物理参数与网页端预览实例一致：拖拽橡皮筋阻尼、松手弹簧回弹、黑白洞切换时的粒子涡旋爆发。
 * 背景坐标使用 dp，绘制时乘以屏幕密度；开关拖拽坐标使用像素。
 */
internal class SingularityParticle(
    var angle: Float,
    var radius: Float,
    var size: Float,
    var twinklePhase: Float,
    var twinkleSpeed: Float,
    var alpha: Float,
    var angularVel: Float = 0f,
    var radialVel: Float = 0f,
    var heat: Float = 0f,
    var prevAngle: Float = angle,
    var prevRadius: Float = radius,
    var hasPrev: Boolean = false
)

internal class SingularityMote(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    val r: Float,
    val a: Float
)

internal class SingularityShockwave(
    val x: Float,
    val y: Float,
    var r: Float,
    val maxR: Float,
    var alpha: Float,
    val red: Int,
    val green: Int,
    val blue: Int,
    var speed: Float
)

internal class SingularityModel(
    initialDark: Boolean,
    private val random: Random = Random.Default
) {
    companion object {
        const val MAX_PARTICLES = 480
        private const val MOTE_COUNT = 42
        private const val TWO_PI = 6.2831855f
    }

    val particles = ArrayList<SingularityParticle>(MAX_PARTICLES)
    val motes = ArrayList<SingularityMote>(MOTE_COUNT)
    val shockwaves = mutableListOf<SingularityShockwave>()

    var touchSlopPx = 12f

    var width = 393f
        private set
    var height = 852f
        private set

    @Volatile var burstX = width * 0.5f
        private set
    @Volatile var burstY = height * 0.42f
        private set

    @Volatile var time = 0f
        private set

    /** 1 = 黑洞深色（视界态），0 = 白洞浅色（辐射态）。 */
    @Volatile var target = if (initialDark) 1f else 0f
        private set
    @Volatile var progress = target
        private set
    @Volatile var velocity = 0f
        private set
    @Volatile var darkness = target
        private set
    @Volatile var eclipseFlash = 0f
        private set
    @Volatile var whiteFlash = 0f
        private set

    @Volatile var isDragging = false
        private set
    @Volatile var hover = 0f
    private var dragStartX = 0f
    private var lastDragX = 0f
    private var dragStartProg = target
    private var travelPx = 120f
    private var dragMoved = false
    private var dragVelPx = 0f

    init {
        initParticles()
        repeat(MOTE_COUNT) {
            motes += SingularityMote(
                x = random.nextFloat(),
                y = random.nextFloat(),
                vx = (random.nextFloat() - 0.5f) * 0.015f,
                vy = -0.008f - random.nextFloat() * 0.014f,
                r = 1f + random.nextFloat() * 2.2f,
                a = 0.12f + random.nextFloat() * 0.25f
            )
        }
    }

    private fun initParticles() {
        particles.clear()
        val maxD = hypot(width, height) * 0.95f
        repeat(MAX_PARTICLES) {
            val angle = random.nextFloat() * TWO_PI
            val rNorm = random.nextFloat().pow(0.64f)
            val radius = 36f + rNorm * maxD
            particles += SingularityParticle(
                angle = angle,
                radius = radius,
                size = 0.55f + random.nextFloat() * 1.45f,
                twinklePhase = random.nextFloat() * TWO_PI,
                twinkleSpeed = 0.6f + random.nextFloat() * 2.1f,
                alpha = 0.18f + random.nextFloat() * 0.78f
            )
        }
    }

    /** 以 dp 更新画布尺寸；只有尺寸显著变化时才重新分布粒子。 */
    fun resize(w: Float, h: Float) {
        if (w < 1f || h < 1f) return
        val oldW = width
        val oldH = height
        if (abs(w - oldW) < 0.5f && abs(h - oldH) < 0.5f) return
        width = w
        height = h
        burstX = w * 0.5f
        burstY = h * 0.42f
        val oldArea = oldW * oldH
        val newArea = w * h
        if (oldArea > 0f && (newArea / oldArea > 1.25f || newArea / oldArea < 0.8f)) {
            initParticles()
        }
    }

    fun setBurstOrigin(x: Float, y: Float) {
        if (x.isFinite() && y.isFinite()) {
            burstX = x
            burstY = y
        }
    }

    fun setTarget(next: Float, animate: Boolean = true) {
        if (next == target) return
        target = next
        if (!animate) {
            progress = next
            velocity = 0f
            darkness = next
            return
        }
        triggerVortex(toBlackHole = next >= 0.5f)
    }

    /** 开始拖拽黑洞。travelPx 为开关行程长度（通常为控件宽度的 0.54 倍）。 */
    fun beginDrag(xPx: Float, travelPx: Float) {
        isDragging = true
        dragMoved = false
        dragStartX = xPx
        lastDragX = xPx
        dragStartProg = progress
        this.travelPx = travelPx.coerceAtLeast(34f)
        dragVelPx = 0f
        velocity = 0f
    }

    /** 拖动中更新黑洞位置（超出两端有 0.2 倍橡皮筋阻尼）。返回归一化拖动速度。 */
    fun updateDrag(xPx: Float): Float {
        if (!isDragging) return 0f
        val dx = xPx - dragStartX
        if (abs(dx) > touchSlopPx) dragMoved = true
        val step = xPx - lastDragX
        dragVelPx = lerp(dragVelPx, step, 0.45f)
        lastDragX = xPx
        var raw = dragStartProg + dx / travelPx
        if (raw < 0f) raw *= 0.2f
        if (raw > 1f) raw = 1f + (raw - 1f) * 0.2f
        progress = raw.coerceIn(-0.08f, 1.08f)
        return (abs(dragVelPx) / 24f).coerceIn(0f, 1f)
    }

    /**
     * 结束拖拽或点击：未移动超过阈值则切换主题；否则按位置与速度阈值 0.52 判定方向。
     * 若目标发生变化会触发涡旋动画，返回最新的目标状态（true = 黑洞深色）。
     */
    fun endDrag(): Boolean {
        if (!isDragging) return target >= 0.5f
        isDragging = false
        val next = if (!dragMoved) {
            if (target == 0f) 1f else 0f
        } else {
            if (progress + dragVelPx * 0.015f >= 0.52f) 1f else 0f
        }
        setTarget(next)
        return next == 1f
    }

    private fun triggerVortex(toBlackHole: Boolean) {
        val maxD = hypot(width, height) * 0.95f
        if (toBlackHole) {
            eclipseFlash = 1f
            shockwaves += SingularityShockwave(
                x = burstX, y = burstY, r = 30f, maxR = maxD * 0.9f,
                alpha = 0.85f, red = 255, green = 168, blue = 86, speed = 1050f
            )
            for (p in particles) {
                val rNorm = random.nextFloat().pow(0.7f)
                p.angle = random.nextFloat() * TWO_PI
                p.radius = 38f + rNorm * maxD
                val invR = 1f / (0.28f + rNorm * 1.6f)
                p.angularVel = (1.7f + random.nextFloat() * 1.55f) * invR
                p.radialVel = -(100f + random.nextFloat() * 200f) * (0.35f + (1f - rNorm) * 0.85f)
                p.heat = 0.65f + (1f - rNorm) * 0.48f
                p.hasPrev = false
            }
        } else {
            whiteFlash = 1f
            shockwaves += SingularityShockwave(
                x = burstX, y = burstY, r = 28f, maxR = maxD * 0.95f,
                alpha = 0.9f, red = 255, green = 218, blue = 138, speed = 1320f
            )
            for (p in particles) {
                val rNorm = random.nextFloat().pow(0.82f)
                p.angle = random.nextFloat() * Math.PI.toFloat() * 2f
                p.radius = 34f + rNorm * maxD * 0.72f
                p.angularVel = -(1.5f + random.nextFloat() * 1.65f) / (0.35f + rNorm * 1.35f)
                p.radialVel = (280f + random.nextFloat() * 480f) * (0.5f + (1f - rNorm) * 0.7f)
                p.heat = 0.86f + random.nextFloat() * 0.24f
                p.hasPrev = false
            }
        }
    }

    fun step(dt: Float) {
        if (dt <= 0f) return
        time += dt
        if (!isDragging) {
            val force = (target - progress) * 175f
            velocity = (velocity + force * dt) * exp(-14.2f * dt)
            progress += velocity * dt
            hover = lerp(hover, if (isDragging) 1f else 0f, 1f - exp(-10f * dt))
            if (abs(target - progress) < 0.0004f && abs(velocity) < 0.0004f) {
                progress = target
                velocity = 0f
            }
        }
        val targetDark = smoothStep(0.32f, 0.94f, progress.coerceIn(0f, 1f))
        darkness = lerp(darkness, targetDark, 1f - exp(-12f * dt))
        eclipseFlash *= exp(-2.3f * dt)
        whiteFlash *= exp(-2.7f * dt)

        if (darkness < 0.99f) {
            for (m in motes) {
                m.x += m.vx * dt
                m.y += m.vy * dt
                if (m.y < -0.05f) { m.y = 1.05f; m.x = random.nextFloat() }
                if (m.x < -0.05f) m.x = 1.05f
                if (m.x > 1.05f) m.x = -0.05f
            }
        }

        val showParticles = darkness > 0.015f || whiteFlash > 0.015f || eclipseFlash > 0.015f
        if (showParticles) {
            val maxD = hypot(width, height) * 0.95f
            for (p in particles) {
                p.prevAngle = p.angle
                p.prevRadius = p.radius
                p.angle += p.angularVel * dt
                p.radius += p.radialVel * dt
                p.angularVel *= exp(-1.45f * dt)
                p.radialVel *= exp(-2.05f * dt)
                p.heat *= exp(-1.3f * dt)
                if (p.radius < 24f) {
                    p.radius = 48f + random.nextFloat() * maxD * 0.9f
                    p.hasPrev = false
                } else if (p.radius > maxD * 1.15f && target == 1f) {
                    p.radius = 48f + random.nextFloat() * maxD * 0.78f
                    p.hasPrev = false
                }
                p.angle += (darkness * 0.012f / (0.35f + (p.radius / maxD) * 1.6f)) * dt
                p.hasPrev = true
            }
        }

        for (i in shockwaves.indices.reversed()) {
            val s = shockwaves[i]
            s.r += s.speed * dt
            s.speed *= exp(-1.9f * dt)
            s.alpha *= exp(-3.2f * dt)
            if (s.alpha < 0.01f || s.r > s.maxR) shockwaves.removeAt(i)
        }
    }
}

internal fun clamp01(value: Float): Float = value.coerceIn(0f, 1f)

internal fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = clamp01((x - edge0) / (edge1 - edge0))
    return t * t * (3f - 2f * t)
}
