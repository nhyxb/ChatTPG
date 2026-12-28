package com.chatgpt.chattpg.ui.singularity

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Stable
internal class SingularityController(initialDark: Boolean) {
    val model = SingularityModel(initialDark)

    /** 每帧递增，Canvas 只在绘制阶段读取它，避免整棵界面重组。 */
    var frame by mutableLongStateOf(0L)
        private set

    fun tick() {
        frame++
    }

    var active by mutableStateOf(true)

    fun setDark(dark: Boolean, animate: Boolean = true) {
        model.setTarget(if (dark) 1f else 0f, animate = animate)
        if (!animate) tick()
    }
}

@Composable
internal fun rememberSingularityController(dark: Boolean): SingularityController {
    val lifecycleOwner = LocalLifecycleOwner.current
    val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val controller = remember { SingularityController(dark) }
    LaunchedEffect(dark) {
        controller.setDark(dark, animate = animatorsEnabled)
        if (!animatorsEnabled) controller.tick()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> controller.active = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> controller.active = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 唯一的物理时钟：背景 Canvas 与 AGSL 开关共用 model 状态，互不重复积分。
    LaunchedEffect(animatorsEnabled) {
        if (!animatorsEnabled) {
            controller.model.step(0.016f)
            controller.tick()
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                if (controller.active) {
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    controller.model.step(dt)
                    controller.tick()
                }
                last = now
            }
        }
    }
    return controller
}

/** 全屏背景：星云 / 白洞光场 + 涡旋粒子 + 主题切换冲击波。 */
@Composable
internal fun SingularityBackdrop(controller: SingularityController, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val tick = controller.frame
        if (tick < 0L || size.width < 2f || size.height < 2f) return@Canvas
        val model = controller.model
        model.resize(size.width / density, size.height / density)
        drawSingularityBackground(model, density)
    }
}

private fun rgb(r: Int, g: Int, b: Int, a: Float = 1f): Color =
    Color(r / 255f, g / 255f, b / 255f, a.coerceIn(0f, 1f))

internal fun DrawScope.drawSingularityBackground(model: SingularityModel, density: Float) {
    val w = size.width
    val h = size.height
    val dark = model.darkness.coerceIn(0f, 1f)
    drawRect(Color(lerp(244f, 5f, dark) / 255f, lerp(240f, 6f, dark) / 255f, lerp(232f, 12f, dark) / 255f))

    val cx = model.burstX * density
    val cy = model.burstY * density
    val maxR = max(w, h) * 0.88f

    if (dark < 0.99f) {
        val la = (1f - dark) * 0.72f
        drawRect(
            Brush.radialGradient(
                0f to Color(1f, 245f / 255f, 212f / 255f, la),
                0.32f to Color(1f, 232f / 255f, 188f / 255f, la * 0.42f),
                0.7f to Color(244f / 255f, 238f / 255f, 226f / 255f, la * 0.1f),
                1f to Color(244f / 255f, 240f / 255f, 232f / 255f, 0f),
                center = Offset(cx, cy), radius = maxR
            )
        )
        for (m in model.motes) {
            val alpha = m.a * (1f - dark)
            if (alpha > 0.004f) {
                drawCircle(
                    rgb(235, 178, 76, alpha),
                    radius = m.r * density,
                    center = Offset(m.x * w, m.y * h)
                )
            }
        }
    }

    if (dark > 0.01f) {
        val da = dark * 0.52f
        drawRect(
            Brush.radialGradient(
                0f to rgb(128, 78, 224, da * 0.34f),
                0.26f to rgb(52, 34, 118, da * 0.36f),
                0.58f to rgb(14, 20, 46, da * 0.28f),
                1f to rgb(5, 6, 12, 0f),
                center = Offset(cx, cy), radius = maxR * 0.82f
            )
        )
        val driftX = w * (0.78f + sin(model.time * 0.14f) * 0.04f)
        val driftY = h * (0.24f + cos(model.time * 0.11f) * 0.04f)
        drawRect(
            Brush.radialGradient(
                0f to rgb(232, 118, 48, da * 0.18f),
                0.45f to rgb(74, 42, 128, da * 0.14f),
                1f to rgb(5, 6, 12, 0f),
                center = Offset(driftX, driftY), radius = maxR * 0.55f
            )
        )
    }

    val showParticles = dark > 0.015f || model.whiteFlash > 0.015f || model.eclipseFlash > 0.015f
    if (showParticles) {
        val blend = if (dark > 0.35f) BlendMode.Plus else BlendMode.SrcOver
        val burstVis = max(model.eclipseFlash, model.whiteFlash * 1.15f)
        for (p in model.particles) {
            val twinkle = 0.5f + 0.5f * sin(model.time * p.twinkleSpeed + p.twinklePhase)
            val alpha = (p.alpha * max(dark * twinkle, burstVis)).coerceIn(0f, 1f)
            if (alpha <= 0.015f) continue
            val heat = p.heat.coerceIn(0f, 1f)
            val cr: Int
            val cg: Int
            val cb: Int
            if (heat > 0.45f) {
                val t = (heat - 0.45f) / 0.55f
                cr = lerp(158f, 255f, t).toInt()
                cg = lerp(116f, 152f, t).toInt()
                cb = lerp(255f, 68f, t).toInt()
            } else {
                val t = heat / 0.45f
                cr = lerp(220f, 158f, t).toInt()
                cg = lerp(232f, 116f, t).toInt()
                cb = 255
            }
            val x = cx + cos(p.angle) * p.radius * density
            val y = cy + sin(p.angle) * p.radius * density
            val px = cx + cos(p.prevAngle) * p.prevRadius * density
            val py = cy + sin(p.prevAngle) * p.prevRadius * density
            val spd = if (p.hasPrev) kotlin.math.hypot(x - px, y - py) / density else 0f
            if (p.hasPrev && spd > 1.25f) {
                val tailA = p.angle - (p.angle - p.prevAngle) * 2.15f
                val tailR = max(24f, p.radius - (p.radius - p.prevRadius) * 2.15f)
                val start = Offset(
                    cx + cos(tailA) * tailR * density,
                    cy + sin(tailA) * tailR * density
                )
                val width = p.size * density * (0.68f + minOf(spd * 0.034f, 0.7f))
                drawLine(
                    rgb(cr, cg, cb, alpha * 0.9f), start, Offset(x, y),
                    strokeWidth = width, cap = StrokeCap.Round, blendMode = blend
                )
            } else if (dark > 0.14f) {
                drawCircle(
                    rgb(cr, cg, cb, alpha * 0.85f),
                    radius = p.size * 0.56f * density,
                    center = Offset(x, y), blendMode = blend
                )
            }
        }
    }

    for (s in model.shockwaves) {
        val alpha = s.alpha * 0.36f
        if (alpha <= 0.001f) continue
        drawCircle(
            rgb(s.red, s.green, s.blue, alpha),
            radius = s.r * density,
            center = Offset(s.x * density, s.y * density),
            style = Stroke(width = (1.6f + s.alpha * 3.8f) * density),
            blendMode = BlendMode.Plus
        )
    }
}
