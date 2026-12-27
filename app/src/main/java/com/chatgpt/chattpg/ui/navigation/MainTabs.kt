package com.chatgpt.chattpg.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.chatgpt.chattpg.R
import com.chatgpt.chattpg.ui.components.CircleIconButton
import com.chatgpt.chattpg.ui.icons.fourCirclesIcon
import com.chatgpt.chattpg.ui.icons.homeRoundedIcon
import com.chatgpt.chattpg.ui.icons.voiceWaveIcon
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.OneUiEmphasized

/** 顶栏和底栏留在原位，只有两栏之间的内容随标签切换。键盘弹出时底栏让位，输入框直接贴在键盘上方。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainTabs(
    more: Boolean,
    drawerOpen: Boolean,
    onTabChange: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVoice: () -> Unit,
    content: @Composable (more: Boolean) -> Unit
) {
    val colors = LocalChatColors.current
    val ink = colors.textPrimary
    // 看动画的目标值而不是当前值：键盘一开始收起底栏就能回落，不必等键盘完全收起再把输入框顶上去。
    val imeOpening = WindowInsets.imeAnimationTarget.getBottom(LocalDensity.current) > 0
    // 底栏收起后由这段间距把输入框和键盘隔开。
    val keyboardGap by animateDpAsState(if (imeOpening) 10.dp else 0.dp, tween(200, easing = OneUiEmphasized), label = "keyboardGap")
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .then(if (drawerOpen) Modifier else Modifier.imePadding())
    ) {
        Box(
            Modifier.fillMaxWidth().height(74.dp).padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            CircleIconButton(
                icon = ImageVector.vectorResource(R.drawable.oui_des_ic_ab_drawer),
                contentDescription = "打开侧栏",
                onClick = onOpenDrawer,
                iconSize = 30.dp,
                modifier = Modifier.align(Alignment.CenterStart)
            )
            AnimatedContent(
                targetState = more,
                modifier = Modifier.align(Alignment.CenterEnd),
                transitionSpec = {
                    (fadeIn(tween(140)) + scaleIn(spring(0.67f, 480f), initialScale = 0.65f)) togetherWith
                        (fadeOut(tween(100)) + scaleOut(tween(130), targetScale = 0.74f))
                },
                label = "tabAction"
            ) { settings ->
                CircleIconButton(
                    icon = if (settings) Icons.Outlined.Settings else remember { voiceWaveIcon() },
                    contentDescription = if (settings) "设置" else "语音模式",
                    onClick = if (settings) onOpenSettings else onOpenVoice,
                    backgroundColor = if (settings) colors.circleButton else colors.primaryButton,
                    tint = if (settings) ink else Color.White,
                    iconSize = 27.dp
                )
            }
        }
        AnimatedContent(
            targetState = more,
            modifier = Modifier.fillMaxWidth().weight(1f),
            transitionSpec = {
                val direction = if (targetState) 1 else -1
                val enter = slideInHorizontally(tween(325, easing = OneUiEmphasized)) { direction * it / 12 }
                val exit = slideOutHorizontally(tween(150)) { -direction * it / 20 }
                val appear = fadeIn(tween(195, 18, LinearOutSlowInEasing))
                val disappear = fadeOut(tween(145, easing = FastOutLinearInEasing))
                ((enter + appear) togetherWith (exit + disappear)).using(null)
            },
            label = "mainTab"
        ) { showMore -> content(showMore) }
        Spacer(Modifier.height(keyboardGap))
        AnimatedVisibility(
            visible = !imeOpening,
            enter = fadeIn(tween(150, delayMillis = 60)) + expandVertically(tween(240, easing = OneUiEmphasized)),
            exit = fadeOut(tween(80)) + shrinkVertically(tween(200, easing = OneUiEmphasized))
        ) {
            Column {
                TabBar(more, onTabChange)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun TabBar(more: Boolean, onTabChange: (Boolean) -> Unit) {
    val colors = LocalChatColors.current
    val layoutDirection = LocalLayoutDirection.current
    val progress by animateFloatAsState(
        if (more) 1f else 0f, spring(dampingRatio = 0.78f, stiffness = 385f), label = "selectedTab"
    )
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 4.dp)
            .height(48.dp).selectableGroup()
    ) {
        // 父容器的一半就是两个标签中心点间的距离。
        Box(
            Modifier.fillMaxWidth(0.5f).graphicsLayer {
                translationX = size.width * progress * if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
            },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(70.dp, 48.dp).graphicsLayer {
                    // Stretch between the two stationary hit targets, then settle back to a capsule.
                    val arc = (4f * progress * (1f - progress)).coerceAtLeast(0f)
                    scaleX = 1f + 0.42f * arc
                    scaleY = 1f - 0.12f * arc
                }.background(colors.selection, CircleShape)
            )
        }
        Row(Modifier.fillMaxSize()) {
            for (isMore in listOf(false, true)) {
                val selected = more == isMore
                val tint by animateColorAsState(
                    if (selected) colors.accent else colors.textSecondary, tween(205), label = "tabIcon"
                )
                val zoom by animateFloatAsState(
                    if (selected) 1.05f else 0.94f, spring(0.52f, 450f), label = "tabScale"
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(70.dp, 48.dp).clip(CircleShape)
                            .selectable(selected, role = Role.Tab) { onTabChange(isMore) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = remember(isMore, selected) {
                                if (isMore) fourCirclesIcon(filled = selected) else homeRoundedIcon(filled = selected)
                            },
                            contentDescription = if (isMore) "更多" else "主页",
                            tint = tint,
                            modifier = Modifier.size(28.dp).graphicsLayer { scaleX = zoom; scaleY = zoom }
                        )
                    }
                }
            }
        }
    }
}
