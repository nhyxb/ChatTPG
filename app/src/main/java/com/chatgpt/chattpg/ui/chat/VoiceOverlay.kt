package com.chatgpt.chattpg.ui.chat

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chatgpt.chattpg.ui.components.CircleIconButton
import com.chatgpt.chattpg.ui.components.FullScreenDialogBars
import com.chatgpt.chattpg.ui.components.ShimmerText
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.reveal
import com.chatgpt.chattpg.util.TtsHelper
import kotlinx.coroutines.delay

private data class VoiceTurn(val user: String, val bot: String, val spokenBot: String)

@Composable
fun VoiceOverlay(
    tts: TtsHelper,
    voiceName: String,
    voiceSpeed: Float,
    onDismiss: () -> Unit
) {
    val colors = LocalChatColors.current
    val script = remember {
        listOf(
            VoiceTurn(
                "给我推荐一个周末放松心情的好去处",
                "不如去城市近郊的山林走走，听听风声和鸟鸣。",
                "不如去城市近郊的山林走走，清晨出发，带上水和一点小零食，听听风声和鸟鸣，会让整个人慢慢松弛下来。"
            ),
            VoiceTurn(
                "再给我一句今天的好心情鼓励",
                "愿你今天被温柔以待，好事正在路上。",
                "愿你今天被温柔以待，那些让你挂心的事都会慢慢有答案，好事正在路上。"
            ),
            VoiceTurn(
                "晚上睡前做点什么更容易入睡？",
                "睡前一小时调暗灯光，远离屏幕，可以试试深呼吸。",
                "睡前一小时试着调暗灯光，放下手机，做几轮四秒吸气、六秒呼气的深呼吸，身体会慢慢进入放松状态。"
            )
        )
    }

    var turnIndex by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf("listening") } // listening / thinking / speaking
    var caption by remember { mutableStateOf("正在聆听，请说出你想聊的内容…") }
    var spokenLength by remember { mutableIntStateOf(0) }

    LaunchedEffect(turnIndex) {
        val current = script[turnIndex % script.size]
        phase = "listening"
        caption = "正在聆听…"
        spokenLength = 0
        delay(900)
        val text = current.user
        for (i in 1..text.length) {
            caption = text.take(i)
            delay(95)
        }
        delay(350)
        phase = "thinking"
        caption = "正在思考…"
        delay(900)
        phase = "speaking"
        val fullBot = current.bot
        tts.speak("voice_overlay_$turnIndex", current.spokenBot, speed = voiceSpeed)
        for (i in 1..fullBot.length) {
            spokenLength = i
            caption = fullBot.take(i)
            delay((75 / voiceSpeed).toLong().coerceAtLeast(26L))
        }
        tts.stop()
        caption = fullBot
        delay(1100)
        turnIndex++
    }

    DisposableEffect(Unit) {
        onDispose { tts.stop() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        FullScreenDialogBars(dark = colors.isDark)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            // 顶部栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "最小化语音",
                    onClick = onDismiss,
                    size = 50.dp
                )
                Text("语音对话", color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                CircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "结束语音",
                    onClick = onDismiss,
                    size = 50.dp
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VoiceOrb(phase)

                Spacer(Modifier.height(30.dp))
                if (phase == "thinking") {
                    ShimmerText("正在思考…", fontSize = 18.sp)
                } else {
                    Text(
                        text = caption,
                        color = colors.textPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 31.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = when (phase) {
                        "listening" -> "聆听中 · $voiceName"
                        "thinking" -> "连接语言模型"
                        else -> "正在播放回复 · 点按跳过本轮"
                    },
                    color = colors.textTertiary,
                    fontSize = 13.sp
                )
            }

            // 底部跳过/下一轮控制
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = if (phase == "speaking") "跳过本轮" else "直接提问示例",
                    color = colors.accent,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.selection)
                        .pressBounce {
                            tts.stop()
                            if (phase == "listening") {
                                caption = script[turnIndex % script.size].user
                                phase = "thinking"
                            } else {
                                turnIndex++
                            }
                        }
                        .padding(horizontal = 26.dp, vertical = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceOrb(phase: String) {
    val loop = rememberInfiniteTransition(label = "voice")
    val rotation by loop.animateFloat(
        0f, 360f, infiniteRepeatable(tween(9600, easing = LinearEasing)), label = "orbit"
    )
    val pulse by loop.animateFloat(
        0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathing"
    )
    val energy by animateFloatAsState(
        when (phase) {
            "speaking" -> 1f
            "thinking" -> 0f
            else -> 0.48f
        },
        spring(0.75f, 350f), label = "voicePhase"
    )
    val spectrum = remember {
        Brush.sweepGradient(listOf(Color(0xFF57D6FF), Color(0xFF456FFF), Color(0xFF9473FF), Color(0xFF57D6FF)))
    }
    Box(Modifier.size(240.dp).reveal(), contentAlignment = Alignment.Center) {
        // The layers rotate independently of the microphone and caption.
        repeat(3) { i ->
            Box(
                Modifier.size(160.dp).graphicsLayer {
                    val amplitude = energy * (0.45f + 0.55f * pulse)
                    rotationZ = (if (i == 1) -rotation else rotation) + 60f * i
                    scaleX = 0.94f + (0.22f + i * 0.12f) * amplitude
                    scaleY = 0.91f + (0.09f + i * 0.05f) * amplitude
                    alpha = 0.32f - i * 0.06f
                }.background(spectrum, CircleShape).border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
            )
        }
        Box(
            Modifier.size(136.dp).graphicsLayer {
                scaleX = 0.95f + 0.1f * energy * pulse
                scaleY = scaleX
                rotationZ = rotation
            }.clip(CircleShape).background(spectrum).background(
                Brush.radialGradient(listOf(Color(0xFF2548CE), Color(0x002548CE)))
            )
        )
        Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(46.dp))
    }
}
