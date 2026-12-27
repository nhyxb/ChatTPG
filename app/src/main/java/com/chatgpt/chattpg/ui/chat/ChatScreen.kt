package com.chatgpt.chattpg.ui.chat

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.data.MockContent
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.reveal
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    vm: ChatViewModel,
    focusRequester: FocusRequester,
    speakingId: String?,
    onOpenVoice: () -> Unit,
    onAttachAction: (AttachAction) -> Unit,
    onImageViewer: (List<Attachment>, Int) -> Unit,
    onPreviewFile: (Attachment) -> Unit,
    onSpeakMessage: (ChatMessage) -> Unit,
    onStopSpeak: () -> Unit,
    onToast: (String) -> Unit,
    onShareMessage: (ChatMessage) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalChatColors.current
    val scope = rememberCoroutineScope()
    val messages = state.activeMessages
    val isEmpty = messages.isEmpty()
    val listState = rememberLazyListState()

    val bottomSlop = with(LocalDensity.current) { 72.dp.roundToPx() }
    val isNearBottom by remember(listState, bottomSlop) {
        derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= bottomSlop }
    }

    // 切换会话时跳到最新一条
    LaunchedEffect(state.activeConversationId) {
        if (!isEmpty) listState.scrollToItem(0)
    }

    // 新消息发出或流式增量时，若用户在底部附近则自动贴底（不打断用户向上翻阅）
    val lastMsgLen = messages.lastOrNull()?.content?.length ?: 0
    val lastMsgAttCount = messages.lastOrNull()?.attachments?.size ?: 0
    LaunchedEffect(messages.size) {
        if (!isEmpty && isNearBottom) listState.animateScrollToItem(0)
    }
    LaunchedEffect(lastMsgLen, lastMsgAttCount) {
        if (!isEmpty && isNearBottom && state.settings.autoScrollStream &&
            !listState.isScrollInProgress && listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // 中部内容区：键盘弹出时自动收缩，保证问候与输入框均不被遮挡
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isEmpty) {
                GreetingBackdrop(compact = WindowInsets.isImeVisible, modifier = Modifier.matchParentSize())
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = MockContent.weekdayGreeting(),
                        modifier = Modifier.reveal(lift = 16.dp),
                        color = colors.textPrimary,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "今天想聊些什么？",
                        modifier = Modifier.reveal(delay = 55),
                        color = colors.textSecondary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.sp,
                        textAlign = TextAlign.Center
                    )
                }

                // 键盘弹出时展示轻量灵感胶囊（键盘收起时隐藏，保持首屏纯净）
                androidx.compose.animation.AnimatedVisibility(
                    visible = WindowInsets.isImeVisible && state.composerText.isEmpty() && state.pendingAttachments.isEmpty(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = fadeIn(tween(160, 65)) + slideInVertically(tween(200)) { it / 4 },
                    exit = fadeOut(tween(90))
                ) {
                    val chips = listOf("圣诞礼物灵感", "Kotlin 代码示例", "生成夜雨猫咪")
                    Row(
                        modifier = Modifier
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
                            imagePending = msg.id in state.pendingImages,
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isNearBottom,
                    enter = fadeIn(tween(140)) + scaleIn(tween(190), initialScale = 0.88f) + slideInVertically(tween(190)) { it / 3 },
                    exit = fadeOut(tween(110)) + scaleOut(tween(130), targetScale = 0.88f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.selection)
                            .pressBounce {
                                scope.launch { listState.animateScrollToItem(0) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "回到底部",
                            tint = colors.accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        val pendingAttachments = state.pendingAttachments
        ComposerSection(
            text = state.composerText,
            isGenerating = state.isGeneratingInActive,
            pendingAttachments = pendingAttachments,
            importingCount = state.importingCount,
            uploads = state.uploads,
            onRetry = vm::retryUpload,
            enterToSend = state.settings.enterToSend,
            onTextChange = vm::setComposerText,
            onSend = { vm.sendCurrent() },
            onStop = { vm.stopGenerating() },
            onAttachAction = onAttachAction,
            onMicClick = onOpenVoice,
            onRemoveAttachment = vm::removePendingAttachment,
            onPreviewAttachment = { att ->
                if (att.kind == com.chatgpt.chattpg.data.model.AttachmentKind.IMAGE) {
                    val imgs = pendingAttachments.filter { it.kind == com.chatgpt.chattpg.data.model.AttachmentKind.IMAGE }
                    onImageViewer(imgs, imgs.indexOfFirst { it.id == att.id }.coerceAtLeast(0))
                } else {
                    onPreviewFile(att)
                }
            },
            focusRequester = focusRequester
        )
    }
}
