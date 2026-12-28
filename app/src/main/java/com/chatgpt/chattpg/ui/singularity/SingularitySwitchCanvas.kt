package com.chatgpt.chattpg.ui.singularity

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

/**
 * 黑洞 × 白洞奇点开关（Compose 原生实现）。
 * API 33+ 使用 AGSL `RuntimeShader` + `ShaderBrush` 在 Canvas 上直接执行实例同款片元着色器；
 * API 32 及以下使用 Canvas 渐变绘制黑洞/白洞胶囊作为降级。
 * 支持点击切换、按住拖动（带橡皮筋阻尼）以及松手弹簧回弹。
 */
@Composable
internal fun SingularitySwitchCanvas(
    controller: SingularityController,
    onDarkChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val model = controller.model
    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { android.graphics.RuntimeShader(SINGULARITY_AGSL) }
                .onFailure { android.util.Log.e("ChatTPGAGSL", "compile failed", it) }
                .getOrNull()
        } else null
    }

    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    role = Role.Switch
                    stateDescription = if (model.target >= 0.5f) "黑洞深色" else "白洞浅色"
                    onClick(label = "切换主题") {
                        val nextDark = model.target < 0.5f
                        model.setTarget(if (nextDark) 1f else 0f)
                        onDarkChange(nextDark)
                        true
                    }
                }
                .pointerInput(model) {
                    val slop = viewConfiguration.touchSlop.coerceAtLeast(8f)
                    model.touchSlopPx = slop
                    val density = this.density
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                        // 胶囊轨道半行程约为 (2*halfSpan + trackR - orbR) * scale ≈ 1.2 * scale（像素）
                        val trackLenPx = min(size.width * 0.80f, size.height * 1.36f) * 1.2f
                        model.beginDrag(down.position.x, trackLenPx)
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val pos = change.position.x
                            if (!change.pressed) {
                                val dark = model.endDrag()
                                change.consume()
                                onDarkChange(dark)
                                break
                            }
                            if (abs(pos - down.position.x) > slop) moved = true
                            if (moved) {
                                model.updateDrag(pos)
                                change.consume()
                            }
                        }
                    }
                }
        ) {
            if (runtimeShader != null) {
                val brush = remember(runtimeShader) { ShaderBrush(runtimeShader) }
                Canvas(Modifier.fillMaxSize()) {
                    // 在绘制阶段读取 frame，确保随物理时钟每帧重绘。
                    controller.frame
                    val w = size.width
                    val h = size.height
                    // 胶囊外部长度 = 2.2 * scale，留出两侧光晕空间并避开 edgeFade 边界。
                    val scalePx = min(w * 0.38f, h * 0.66f)
                    runtimeShader.setFloatUniform("u_res", w, h)
                    runtimeShader.setFloatUniform("u_time", model.time)
                    runtimeShader.setFloatUniform("u_progress", model.progress)
                    runtimeShader.setFloatUniform("u_darkness", model.darkness)
                    runtimeShader.setFloatUniform("u_hover", model.hover)
                    runtimeShader.setFloatUniform("u_eclipseFlash", model.eclipseFlash)
                    runtimeShader.setFloatUniform("u_padScale", scalePx / h.coerceAtLeast(1f))
                    drawRect(brush = brush)
                }
            } else {
                FallbackSingularitySwitch(model, controller)
            }
        }
    }
}

@Composable
private fun FallbackSingularitySwitch(model: SingularityModel, controller: SingularityController) {
    Canvas(Modifier.fillMaxSize()) {
        controller.frame
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val trackH = min(w * 0.82f, h * 0.82f) * 0.44f
        val halfSpan = trackH * 1.28f
        val orbR = trackH * 0.39f
        val leftX = cx - halfSpan
        val rightX = cx + halfSpan
        val progress = model.progress.coerceIn(-0.08f, 1.08f)
        val dark = model.darkness.coerceIn(0f, 1f)
        val bhX = leftX + (rightX - leftX) * progress
        val whAlpha = 1f - smoothStep(0.88f, 1f, progress.coerceIn(0f, 1f))

        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF202436), Color(0xFFE0DAD2)),
                startX = leftX, endX = rightX
            ),
            topLeft = Offset(leftX - trackH * 0.48f, cy - trackH * 0.48f),
            size = Size(halfSpan * 2f + trackH * 0.96f, trackH * 0.96f),
            cornerRadius = CornerRadius(trackH * 0.48f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    Color(0xFFFFF3D6).copy(alpha = whAlpha),
                    Color(0xFFFFB347).copy(alpha = whAlpha * 0.9f),
                    Color(0xFFFFB347).copy(alpha = 0f)
                ),
                center = Offset(rightX, cy), radius = orbR * 1.35f
            ),
            radius = orbR * 1.35f, center = Offset(rightX, cy)
        )
        drawCircle(
            color = Color(0xFFFFD28A).copy(alpha = 0.35f + dark * 0.4f),
            radius = orbR * 1.25f, center = Offset(bhX, cy),
            style = Stroke(width = orbR * 0.22f)
        )
        drawCircle(color = Color(0xFF04050A), radius = orbR, center = Offset(bhX, cy))
        drawCircle(
            color = Color(0xFFFFE2B8),
            radius = orbR * 1.03f, center = Offset(bhX, cy),
            style = Stroke(width = 2.2f)
        )
    }
}
