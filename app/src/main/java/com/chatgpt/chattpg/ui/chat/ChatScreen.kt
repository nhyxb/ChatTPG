package com.chatgpt.chattpg.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.data.MockContent
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.ui.components.CircleIconButton
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.icons.menuTwoLinesIcon
import com.chatgpt.chattpg.ui.icons.voiceWaveIcon
import com.chatgpt.chattpg.ui.theme.LocalChatColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    vm: ChatViewModel,
    focusRequester: FocusRequester,
    isAttachSheetOpen: Boolean,
    speakingId: String?,
    onOpenDrawer: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenAttachSheet: () -> Unit,
    onOpenModelSheet: () -> Unit,
    onOpenMore: () -> Unit,
    onImageViewer: (List<Attachment>, Int) -> Unit,
    onPreviewFile: (Attachment) -> Unit,
    onSpeakMessage: (ChatMessage) -> Unit,
    onStopSpeak: () -> Unit,
    onToast: (String) -> Unit,
    onShareMessage: (ChatMessage) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalChatColors.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val messages = state.activeMessages
    val isEmpty = messages.isEmpty()
    val listState = rememberLazyListState()

    val isNearBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex <= 1 }
    }

    // 切换会话时跳到最新一条
    LaunchedEffect(state.activeConversationId) {
        if (!isEmpty) listState.scrollToItem(0)
    }

    // 新消息发出或流式增量时，若用户在底部附近则自动贴底（不打断用户向上翻阅）
    val lastMsgLen = messages.lastOrNull()?.content?.length ?: 0
    val lastMsgAttCount = messages.lastOrNull()?.attachments?.size ?: 0
    LaunchedEffect(state.activeMessages.size) {
        if (!isEmpty && isNearBottom) listState.animateScrollToItem(0)
    }
    LaunchedEffect(lastMsgLen, lastMsgAttCount) {
        if (!isEmpty && isNearBottom && state.settings.autoScrollStream) {
            listState.scrollToItem(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // 顶部栏：与参考图一致的左右深灰圆钮
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(74.dp)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            CircleIconButton(
                icon = menuTwoLinesIcon(colors.textPrimary),
                contentDescription = "打开侧栏",
                onClick = onOpenDrawer,
                size = 54.dp,
                iconSize = 27.dp,
                modifier = Modifier.align(Alignment.CenterStart)
            )

            if (!isEmpty) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(50))
                        .pressBounce(onClick = onOpenModelSheet)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.settings.selectedModel,
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 156.dp)
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "切换模型",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            CircleIconButton(
                icon = voiceWaveIcon(colors.textPrimary),
                contentDescription = "语音模式",
                onClick = onOpenVoice,
                size = 54.dp,
                iconSize = 27.dp,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        // 中部内容区：键盘弹出时自动收缩，保证问候与输入框均不被遮挡
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isEmpty) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = MockContent.weekdayGreeting(),
                        color = colors.textPrimary,
                        fontSize = 29.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "今天想聊些什么？",
                        color = colors.textSecondary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.5.sp,
                        textAlign = TextAlign.Center
                    )
                }

                // 键盘弹出时展示轻量灵感胶囊（键盘收起时隐藏，保持首屏纯净）
                if (WindowInsets.isImeVisible && state.composerText.isEmpty() && state.pendingAttachments.isEmpty()) {
                    val chips = listOf("圣诞礼物灵感", "Kotlin 代码示例", "生成夜雨猫咪")
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp, start = 18.dp, end = 18.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        chips.forEach { chip ->
                            Text(
                                text = chip,
                                color = colors.textPrimary,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.card)
                                    .border(1.dp, colors.border, RoundedCornerShape(50))
                                    .pressBounce { vm.sendCurrent(overrideText = chip) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            } else {
                val reversed = remember(messages) { messages.asReversed() }
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = reversed,
                        key = { _, item -> item.id },
                        contentType = { _, item -> item.role }
                    ) { index, msg ->
                        MessageItem(
                            message = msg,
                            isLastAssistant = index == 0 && msg.role == com.chatgpt.chattpg.data.model.MessageRole.ASSISTANT,
                            speakingId = speakingId,
                            onSpeak = onSpeakMessage,
                            onStopSpeak = onStopSpeak,
                            onCopy = onToast,
                            onRegenerate = { vm.regenerate(msg.id) },
                            onDelete = { vm.deleteMessage(msg.id) },
                            onEditResend = { text -> vm.editAndResend(msg.id, text) },
                            onFeedback = { value -> vm.setFeedback(msg.id, value) },
                            onSwitchMockAndRetry = {
                                vm.regenerate(msg.id, mock = true)
                            },
                            onImageClick = onImageViewer,
                            onShareMessage = onShareMessage,
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isNearBottom,
                    enter = fadeIn() + scaleIn(initialScale = 0.8f) + slideInVertically(initialOffsetY = { it / 2 }),
                    exit = fadeOut() + scaleOut(targetScale = 0.8f) + slideOutVertically(targetOffsetY = { it / 2 }),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.composer)
                            .border(1.dp, colors.border, CircleShape)
                            .pressBounce {
                                scope.launch { listState.animateScrollToItem(0) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "回到底部",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        ComposerSection(
            state = state,
            onTextChange = vm::setComposerText,
            onSend = { vm.sendCurrent() },
            onStop = { vm.stopGenerating() },
            onPlusClick = onOpenAttachSheet,
            onMicClick = onOpenVoice,
            onHomeClick = { vm.newChat() },
            onMoreClick = onOpenMore,
            onRemoveAttachment = vm::removePendingAttachment,
            onPreviewAttachment = { att ->
                if (att.kind == com.chatgpt.chattpg.data.model.AttachmentKind.IMAGE) {
                    val imgs = state.pendingAttachments.filter { it.kind == com.chatgpt.chattpg.data.model.AttachmentKind.IMAGE }
                    onImageViewer(imgs, imgs.indexOfFirst { it.id == att.id }.coerceAtLeast(0))
                } else {
                    onPreviewFile(att)
                }
            },
            focusRequester = focusRequester,
            isAttachSheetOpen = isAttachSheetOpen
        )
    }
}

