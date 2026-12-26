package com.chatgpt.chattpg.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.ui.components.CircleIconButton
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.icons.fourCirclesIcon
import com.chatgpt.chattpg.ui.icons.homeRoundedIcon
import com.chatgpt.chattpg.ui.icons.menuTwoLinesIcon
import com.chatgpt.chattpg.ui.icons.voiceWaveIcon
import com.chatgpt.chattpg.ui.theme.LocalChatColors

/** 顶栏和底栏留在原位，只有两栏之间的内容随标签切换。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainTabs(
    more: Boolean,
    chatModel: String?,
    drawerOpen: Boolean,
    onTabChange: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenModel: () -> Unit,
    content: @Composable (more: Boolean) -> Unit
) {
    val colors = LocalChatColors.current
    val ink = colors.textPrimary
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .then(if (drawerOpen) Modifier else Modifier.imePadding())
    ) {
        Box(
            Modifier.fillMaxWidth().height(74.dp).padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            CircleIconButton(
                icon = remember(ink) { menuTwoLinesIcon(ink) },
                contentDescription = "打开侧栏",
                onClick = onOpenDrawer,
                iconSize = 27.dp,
                modifier = Modifier.align(Alignment.CenterStart)
            )
            if (!more && chatModel != null) {
                Row(
                    Modifier.padding(horizontal = 56.dp).clip(CircleShape)
                        .pressBounce(onClick = onOpenModel).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        chatModel, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, "切换模型", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
            AnimatedContent(
                targetState = more,
                modifier = Modifier.align(Alignment.CenterEnd),
                transitionSpec = { fadeIn(tween(140, 15)) togetherWith fadeOut(tween(130)) },
                label = "tabAction"
            ) { settings ->
                CircleIconButton(
                    icon = if (settings) Icons.Outlined.Settings else remember(ink) { voiceWaveIcon(ink) },
                    contentDescription = if (settings) "设置" else "语音模式",
                    onClick = if (settings) onOpenSettings else onOpenVoice,
                    iconSize = 27.dp
                )
            }
        }
        AnimatedContent(
            targetState = more,
            modifier = Modifier.fillMaxWidth().weight(1f),
            transitionSpec = {
                val direction = if (targetState) 1 else -1
                val enter = slideInHorizontally(tween(260, easing = LinearOutSlowInEasing)) { direction * it / 12 }
                val exit = slideOutHorizontally(tween(150)) { -direction * it / 20 }
                val appear = fadeIn(tween(195, 18, LinearOutSlowInEasing))
                val disappear = fadeOut(tween(145, easing = FastOutLinearInEasing))
                ((enter + appear) togetherWith (exit + disappear)).using(null)
            },
            label = "mainTab"
        ) { showMore -> content(showMore) }
        AnimatedVisibility(
            visible = (more || chatModel == null) && (drawerOpen || !WindowInsets.isImeVisible),
            enter = expandVertically(tween(210)) + fadeIn(tween(140, 55)),
            exit = shrinkVertically(tween(175)) + fadeOut(tween(100))
        ) {
            TabBar(more, onTabChange)
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun TabBar(more: Boolean, onTabChange: (Boolean) -> Unit) {
    val colors = LocalChatColors.current
    val progress by animateFloatAsState(
        if (more) 1f else 0f, tween(250, easing = FastOutSlowInEasing), label = "selectedTab"
    )
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 4.dp)
            .height(48.dp).selectableGroup()
    ) {
        // 父容器的一半就是两个标签中心点间的距离。
        Box(
            Modifier.fillMaxWidth(0.5f).graphicsLayer { translationX = size.width * progress },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(70.dp, 48.dp).background(colors.card, CircleShape))
        }
        Row(Modifier.fillMaxSize()) {
            for (isMore in listOf(false, true)) {
                val selected = more == isMore
                val tint = if (selected) colors.textPrimary else colors.textSecondary
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(70.dp, 48.dp).clip(CircleShape)
                            .selectable(selected, role = Role.Tab) { onTabChange(isMore) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = remember(isMore, tint, selected) {
                                if (isMore) fourCirclesIcon(tint, selected) else homeRoundedIcon(tint, selected)
                            },
                            contentDescription = if (isMore) "更多" else "主页",
                            tint = tint,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}
