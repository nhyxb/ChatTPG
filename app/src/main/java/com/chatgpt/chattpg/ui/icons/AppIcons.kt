package com.chatgpt.chattpg.ui.icons

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun PathBuilder.addCircle(cx: Float, cy: Float, r: Float) {
    val k = 0.55228475f * r
    moveTo(cx, cy - r)
    curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy)
    curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r)
    curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy)
    curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r)
    close()
}

/** 截图中的双线菜单图标：上长线、下短线，圆头描边。 */
fun menuTwoLinesIcon(color: Color = Color.White): ImageVector =
    ImageVector.Builder(name = "MenuTwoLines", defaultWidth = 32.dp, defaultHeight = 32.dp, viewportWidth = 32f, viewportHeight = 32f)
        .apply {
            path(stroke = SolidColor(color), strokeLineWidth = 2.5f, strokeLineCap = StrokeCap.Round) {
                moveTo(6f, 11.5f)
                lineTo(26f, 11.5f)
            }
            path(stroke = SolidColor(color), strokeLineWidth = 2.5f, strokeLineCap = StrokeCap.Round) {
                moveTo(6f, 20.5f)
                lineTo(19f, 20.5f)
            }
        }.build()

/** 语音波纹图标：5 根不同高度的圆头竖条。 */
fun voiceWaveIcon(color: Color = Color.White): ImageVector =
    ImageVector.Builder(name = "VoiceWave", defaultWidth = 32.dp, defaultHeight = 32.dp, viewportWidth = 32f, viewportHeight = 32f)
        .apply {
            val xs = floatArrayOf(5f, 10.5f, 16f, 21.5f, 27f)
            val halfH = floatArrayOf(4.2f, 8.2f, 11.5f, 7.2f, 3.4f)
            for (i in xs.indices) {
                path(stroke = SolidColor(color), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round) {
                    moveTo(xs[i], 16f - halfH[i])
                    lineTo(xs[i], 16f + halfH[i])
                }
            }
        }.build()

/** 四个空心圆组成的 2x2「更多」图标。 */
fun fourCirclesIcon(color: Color = Color.White): ImageVector =
    ImageVector.Builder(name = "FourCircles", defaultWidth = 32.dp, defaultHeight = 32.dp, viewportWidth = 32f, viewportHeight = 32f)
        .apply {
            val positions = listOf(9f to 9f, 23f to 9f, 9f to 23f, 23f to 23f)
            positions.forEach { (cx, cy) ->
                path(stroke = SolidColor(color), strokeLineWidth = 2.2f) {
                    addCircle(cx, cy, 4.3f)
                }
            }
        }.build()

/** 圆润房屋轮廓（带小门洞）。 */
fun homeRoundedIcon(color: Color = Color.White, filled: Boolean = false): ImageVector {
    val builder = ImageVector.Builder(name = "HomeRounded", defaultWidth = 32.dp, defaultHeight = 32.dp, viewportWidth = 32f, viewportHeight = 32f)
    if (filled) {
        builder.path(fill = SolidColor(color), pathFillType = PathFillType.EvenOdd) {
            moveTo(4.5f, 14.5f)
            curveTo(4.5f, 13.4f, 4.9f, 12.3f, 5.8f, 11.5f)
            lineTo(13.2f, 4.9f)
            curveTo(14.8f, 3.6f, 17.2f, 3.6f, 18.8f, 4.9f)
            lineTo(26.2f, 11.5f)
            curveTo(27.1f, 12.3f, 27.5f, 13.4f, 27.5f, 14.5f)
            lineTo(27.5f, 25f)
            curveTo(27.5f, 26.4f, 26.4f, 27.5f, 25f, 27.5f)
            lineTo(7f, 27.5f)
            curveTo(5.6f, 27.5f, 4.5f, 26.4f, 4.5f, 25f)
            close()
            moveTo(13.5f, 27.5f)
            lineTo(13.5f, 21f)
            curveTo(13.5f, 19.6f, 14.6f, 18.5f, 16f, 18.5f)
            curveTo(17.4f, 18.5f, 18.5f, 19.6f, 18.5f, 21f)
            lineTo(18.5f, 27.5f)
            close()
        }
    } else {
        builder.path(stroke = SolidColor(color), strokeLineWidth = 2.3f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(6.2f, 13.2f)
            lineTo(6.2f, 25f)
            curveTo(6.2f, 26.1f, 7.1f, 27f, 8.2f, 27f)
            lineTo(23.8f, 27f)
            curveTo(24.9f, 27f, 25.8f, 26.1f, 25.8f, 25f)
            lineTo(25.8f, 13.2f)
        }
        builder.path(stroke = SolidColor(color), strokeLineWidth = 2.3f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(3.8f, 13.6f)
            lineTo(13.8f, 4.8f)
            curveTo(15f, 3.8f, 17f, 3.8f, 18.2f, 4.8f)
            lineTo(28.2f, 13.6f)
        }
        builder.path(stroke = SolidColor(color), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
            moveTo(13.2f, 27f)
            lineTo(13.2f, 21f)
            curveTo(13.2f, 19.3f, 14.3f, 18.2f, 16f, 18.2f)
            curveTo(17.7f, 18.2f, 18.8f, 19.3f, 18.8f, 21f)
            lineTo(18.8f, 27f)
        }
    }
    return builder.build()
}

/** 新建聊天铅笔图标（圆角方框 + 斜铅笔）。 */
fun composePencilIcon(color: Color = Color.White): ImageVector =
    ImageVector.Builder(name = "ComposePencil", defaultWidth = 32.dp, defaultHeight = 32.dp, viewportWidth = 32f, viewportHeight = 32f)
        .apply {
            path(stroke = SolidColor(color), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(24f, 17f)
                lineTo(24f, 24f)
                curveTo(24f, 25.7f, 22.7f, 27f, 21f, 27f)
                lineTo(8f, 27f)
                curveTo(6.3f, 27f, 5f, 25.7f, 5f, 24f)
                lineTo(5f, 11f)
                curveTo(5f, 9.3f, 6.3f, 8f, 8f, 8f)
                lineTo(15f, 8f)
            }
            path(stroke = SolidColor(color), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(22.5f, 4.8f)
                lineTo(27.2f, 9.5f)
                lineTo(15.5f, 21.2f)
                lineTo(10f, 22.2f)
                lineTo(11f, 16.7f)
                close()
            }
        }.build()

/** 礼物 + 小心形（自定义 ChatGPT 卡片图标）。 */
fun giftCustomIcon(color: Color = Color.White): ImageVector =
    ImageVector.Builder(name = "GiftCustom", defaultWidth = 32.dp, defaultHeight = 32.dp, viewportWidth = 32f, viewportHeight = 32f)
        .apply {
            path(stroke = SolidColor(color), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                // 盒身
                moveTo(8f, 14f)
                lineTo(8f, 26f)
                lineTo(21f, 26f)
                lineTo(21f, 14f)
                // 盒盖
                moveTo(6f, 11f)
                curveTo(6f, 9.5f, 7f, 8.5f, 8.5f, 8.5f)
                lineTo(22f, 8.5f)
                curveTo(23.5f, 8.5f, 24.5f, 9.5f, 24.5f, 11f)
                curveTo(24.5f, 12.5f, 23.5f, 13.5f, 22f, 13.5f)
                lineTo(8.5f, 13.5f)
                curveTo(7f, 13.5f, 6f, 12.5f, 6f, 11f)
                // 竖丝带
                moveTo(14.5f, 13.5f)
                lineTo(14.5f, 26f)
            }
            path(stroke = SolidColor(color), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                // 顶部小花结
                moveTo(14.5f, 8.5f)
                curveTo(10.5f, 8.5f, 10f, 4.5f, 12.5f, 4.5f)
                curveTo(14f, 4.5f, 14.5f, 6f, 14.5f, 8.5f)
                curveTo(14.5f, 6f, 15f, 4.5f, 16.5f, 4.5f)
                curveTo(19f, 4.5f, 18.5f, 8.5f, 14.5f, 8.5f)
            }
            path(stroke = SolidColor(color), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                // 右上角小爱心
                moveTo(25.5f, 23.5f)
                curveTo(23f, 21.5f, 23.2f, 18.8f, 25.1f, 18.8f)
                curveTo(25.9f, 18.8f, 26.4f, 19.4f, 26.5f, 20f)
                curveTo(26.6f, 19.4f, 27.1f, 18.8f, 27.9f, 18.8f)
            }
        }.build()

/**
 * 类 OpenAI 六瓣几何结标志（代码绘制，用于助手思考标识与品牌位）。
 */
@Composable
fun ChatGptMark(
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    color: Color = Color.White,
    strokeWidth: Float = 2.2f
) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.minDimension
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = w * 0.42f
        val innerR = w * 0.21f
        val sw = strokeWidth * (w / 32f)
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        for (i in 0 until 6) {
            val angleDeg = i * 60f - 30f
            val a = Math.toRadians(angleDeg.toDouble())
            val b = Math.toRadians((angleDeg + 60f).toDouble())
            val c = Math.toRadians((angleDeg + 120f).toDouble())
            val p1 = androidx.compose.ui.geometry.Offset((cx + outerR * cos(a)).toFloat(), (cy + outerR * sin(a)).toFloat())
            val p2 = androidx.compose.ui.geometry.Offset((cx + innerR * cos(b)).toFloat(), (cy + innerR * sin(b)).toFloat())
            val p3 = androidx.compose.ui.geometry.Offset((cx + innerR * cos(c)).toFloat(), (cy + innerR * sin(c)).toFloat())
            val p4 = androidx.compose.ui.geometry.Offset((cx + outerR * cos(c)).toFloat(), (cy + outerR * sin(c)).toFloat())
            drawLine(color, p1, p2, strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color, p2, p3, strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color, p3, p4, strokeWidth = sw, cap = StrokeCap.Round)
        }
        drawCircle(color.copy(alpha = 0.0f), radius = outerR)
    }
}

/** 空心描边麦克风图标（参考图右下胶囊样式）。 */
fun micOutlineIcon(color: Color = Color.White): ImageVector =
    ImageVector.Builder(name = "MicOutline", defaultWidth = 32.dp, defaultHeight = 32.dp, viewportWidth = 32f, viewportHeight = 32f)
        .apply {
            path(stroke = SolidColor(color), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(16f, 4.2f)
                curveTo(18.7f, 4.2f, 20.2f, 5.8f, 20.2f, 8.4f)
                lineTo(20.2f, 13.6f)
                curveTo(20.2f, 16.2f, 18.7f, 17.8f, 16f, 17.8f)
                curveTo(13.3f, 17.8f, 11.8f, 16.2f, 11.8f, 13.6f)
                lineTo(11.8f, 8.4f)
                curveTo(11.8f, 5.8f, 13.3f, 4.2f, 16f, 4.2f)
                close()
            }
            path(stroke = SolidColor(color), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(7.2f, 13.2f)
                curveTo(7.2f, 18.4f, 10.8f, 20.8f, 16f, 20.8f)
                curveTo(21.2f, 20.8f, 24.8f, 18.4f, 24.8f, 13.2f)
            }
            path(stroke = SolidColor(color), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(16f, 20.8f)
                lineTo(16f, 27f)
                moveTo(12.5f, 27f)
                lineTo(19.5f, 27f)
            }
        }.build()

/** 圆角方框内折线图（设置-用量与限额图标）。 */
fun usageChartIcon(color: Color = Color.White): ImageVector =
    ImageVector.Builder(name = "UsageChart", defaultWidth = 32.dp, defaultHeight = 32.dp, viewportWidth = 32f, viewportHeight = 32f)
        .apply {
            path(stroke = SolidColor(color), strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(10f, 5.5f)
                lineTo(22f, 5.5f)
                curveTo(24.5f, 5.5f, 26.5f, 7.5f, 26.5f, 10f)
                lineTo(26.5f, 22f)
                curveTo(26.5f, 24.5f, 24.5f, 26.5f, 22f, 26.5f)
                lineTo(10f, 26.5f)
                curveTo(7.5f, 26.5f, 5.5f, 24.5f, 5.5f, 22f)
                lineTo(5.5f, 10f)
                curveTo(5.5f, 7.5f, 7.5f, 5.5f, 10f, 5.5f)
            }
            path(stroke = SolidColor(color), strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9.5f, 19.5f)
                lineTo(13.5f, 14f)
                lineTo(17.5f, 17f)
                lineTo(22.5f, 11f)
            }
        }.build()
