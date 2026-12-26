package com.chatgpt.chattpg.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.ui.components.ComposerAttachmentTray
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.icons.fourCirclesIcon
import com.chatgpt.chattpg.ui.icons.homeRoundedIcon
import com.chatgpt.chattpg.ui.icons.micOutlineIcon
import com.chatgpt.chattpg.ui.theme.LocalChatColors

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ComposerSection(
    state: ChatUiState,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onPlusClick: () -> Unit,
    onMicClick: () -> Unit,
    onHomeClick: () -> Unit,
    onMoreClick: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onPreviewAttachment: (Attachment) -> Unit,
    focusRequester: FocusRequester,
    isAttachSheetOpen: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalChatColors.current
    val keyboard = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }
    val text = state.composerText
    val isGenerating = state.isGeneratingInActive
    val canSend = text.isNotBlank() || state.pendingAttachments.isNotEmpty()
    val isImeVisible = WindowInsets.isImeVisible

    val cornerRadius by animateDpAsState(
        targetValue = if (text.length > 38 || text.contains("\n") || state.pendingAttachments.isNotEmpty()) 28.dp else 31.dp,
        animationSpec = tween(220),
        label = "composerCorner"
    )
    val plusRotation by animateFloatAsState(
        targetValue = if (isAttachSheetOpen) 45f else 0f,
        animationSpec = tween(240),
        label = "plusRotation"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = 20.dp)
    ) {
        ComposerAttachmentTray(
            attachments = state.pendingAttachments,
            importingCount = state.importingCount,
            onRemove = onRemoveAttachment,
            onPreview = onPreviewAttachment
        )

        // 主输入胶囊
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .clip(RoundedCornerShape(cornerRadius))
                .background(colors.composer)
                .border(1.dp, colors.border, RoundedCornerShape(cornerRadius))
                .pressBounce(pressedScale = 1f) {
                    if (!isFocused) {
                        focusRequester.requestFocus()
                        keyboard?.show()
                    }
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // + 按钮
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .pressBounce(onClick = onPlusClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "添加附件或工具",
                    tint = colors.textPrimary,
                    modifier = Modifier
                        .size(29.dp)
                        .rotate(plusRotation)
                )
            }

            // 文本区域：空且未聚焦时居中占位（还原截图效果），聚焦后左对齐
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp),
                contentAlignment = if (text.isEmpty() && !isFocused) Alignment.Center else Alignment.CenterStart
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { isFocused = it.isFocused },
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        textAlign = if (text.isEmpty() && !isFocused) TextAlign.Center else TextAlign.Start,
                        fontWeight = FontWeight.Normal
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = if (state.settings.enterToSend) ImeAction.Send else ImeAction.Default
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (canSend) {
                                onSend()
                            }
                        },
                        onDone = { keyboard?.hide() }
                    ),
                    decorationBox = { innerTextField ->
                        if (text.isEmpty()) {
                            Text(
                                text = "询问 ChatTPG",
                                color = if (isFocused) colors.textSecondary.copy(alpha = 0.82f) else colors.textSecondary,
                                fontSize = 20.sp,
                                textAlign = if (!isFocused) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = if (isFocused) 5.dp else 0.dp),
                                maxLines = 1
                            )
                        }
                        innerTextField()
                    }
                )
            }

            Spacer(Modifier.width(4.dp))

            // 右侧麦克风 / 发送 / 停止 平滑切换
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = when {
                        isGenerating && text.isEmpty() -> "stop"
                        canSend -> "send"
                        isGenerating -> "stop"
                        else -> "mic"
                    },
                    transitionSpec = {
                        (fadeIn(tween(160)) + scaleIn(initialScale = 0.65f, animationSpec = tween(180)))
                            .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.65f, animationSpec = tween(140)))
                    },
                    label = "composerRightAction"
                ) { mode ->
                    when (mode) {
                        "send" -> {
                            Box(
                                modifier = Modifier
                                    .size(35.dp)
                                    .clip(CircleShape)
                                    .background(colors.textPrimary)
                                    .pressBounce(pressedScale = 0.88f, onClick = onSend),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowUpward,
                                    contentDescription = "发送",
                                    tint = colors.background,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        }
                        "stop" -> {
                            Box(
                                modifier = Modifier
                                    .size(35.dp)
                                    .clip(CircleShape)
                                    .background(colors.textPrimary)
                                    .pressBounce(pressedScale = 0.88f, onClick = onStop),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(colors.background)
                                )
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .pressBounce(onClick = onMicClick),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = micOutlineIcon(colors.textPrimary),
                                    contentDescription = "语音输入",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部 Home / More 导航条（参考图首屏；键盘弹出或有消息时收起）
        AnimatedVisibility(
            visible = state.activeMessages.isEmpty() && !isImeVisible,
            enter = expandVertically(tween(240)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(180))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 10.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 66.dp, height = 46.dp)
                        .clip(CircleShape)
                        .background(colors.card)
                        .pressBounce(onClick = onHomeClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = homeRoundedIcon(colors.textPrimary, filled = true),
                        contentDescription = "主页",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .pressBounce(onClick = onMoreClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = fourCirclesIcon(colors.textPrimary),
                        contentDescription = "更多",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(27.dp)
                    )
                }
            }
        }

        // 非首页且键盘收起时留出底部导航条安全间距
        if (state.activeMessages.isNotEmpty() || isImeVisible) {
            Spacer(Modifier.navigationBarsPadding().height(4.dp))
        }
    }
}
