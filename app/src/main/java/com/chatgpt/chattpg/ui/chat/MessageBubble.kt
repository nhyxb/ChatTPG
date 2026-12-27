package com.chatgpt.chattpg.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.R
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.data.model.MessageRole
import com.chatgpt.chattpg.data.model.MessageStatus
import com.chatgpt.chattpg.ui.components.FilePreviewDialog
import com.chatgpt.chattpg.ui.components.MarkdownContent
import com.chatgpt.chattpg.ui.components.MessageAttachments
import com.chatgpt.chattpg.ui.components.ShimmerText
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.reveal

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageItem(
    message: ChatMessage,
    isLastAssistant: Boolean,
    speakingId: String?,
    onSpeak: (ChatMessage) -> Unit,
    onStopSpeak: () -> Unit,
    onCopy: (String) -> Unit,
    onRegenerate: () -> Unit,
    onDelete: () -> Unit,
    onEditResend: (String) -> Unit,
    onFeedback: (Int) -> Unit,
    onSwitchMockAndRetry: () -> Unit,
    onImageClick: (List<Attachment>, Int) -> Unit,
    onShareMessage: (ChatMessage) -> Unit,
    imagePending: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalChatColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var showContextSheet by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var previewFile by remember { mutableStateOf<Attachment?>(null) }
    var showTextSelection by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (message.role == MessageRole.USER) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.End
            ) {
                if (message.attachments.isNotEmpty()) {
                    MessageAttachments(
                        attachments = message.attachments,
                        onImageClick = onImageClick,
                        onFileClick = { previewFile = it },
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                if (message.content.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 308.dp)
                            .clip(RoundedCornerShape(24.dp, 24.dp, 8.dp, 24.dp))
                            .background(colors.userBubble)
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showContextSheet = true
                                }
                            )
                            .padding(horizontal = 17.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = message.content,
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            lineHeight = 24.sp
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                AnimatedVisibility(
                    visible = message.status == MessageStatus.THINKING && message.content.isEmpty(),
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(100)) + shrinkVertically(tween(165))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(24.dp).scale(1.65f)
                        )
                        Spacer(Modifier.width(10.dp))
                        ShimmerText(text = "正在思考…", fontSize = 15.sp)
                    }
                }

                if (message.reasoning.isNotBlank()) {
                    var expanded by remember { mutableStateOf(false) }
                    Column(modifier = Modifier.padding(bottom = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { expanded = !expanded }
                                .padding(vertical = 4.dp)
                        ) {
                            Text("思考过程", color = colors.textTertiary, fontSize = 13.sp)
                            Icon(
                                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        AnimatedVisibility(visible = expanded) {
                            Text(
                                message.reasoning,
                                color = colors.textTertiary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }
                }

                if (message.content.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showContextSheet = true
                                }
                            )
                    ) {
                        MarkdownContent(
                            markdown = message.content,
                            showCursor = message.status == MessageStatus.STREAMING,
                            fontSizeSp = 16f
                        )
                    }
                }

                // 助手回复携带的图片（如生成结果）紧跟在正文之后
                if (message.attachments.isNotEmpty()) {
                    MessageAttachments(
                        attachments = message.attachments,
                        onImageClick = onImageClick,
                        onFileClick = { previewFile = it },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                AnimatedVisibility(
                    visible = imagePending && message.status == MessageStatus.STREAMING,
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(100)) + shrinkVertically(tween(165))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(24.dp).scale(1.65f)
                        )
                        Spacer(Modifier.width(10.dp))
                        ShimmerText(text = "正在生成图片…", fontSize = 15.sp)
                    }
                }

                if (message.status == MessageStatus.STOPPED) {
                    Text(
                        "已停止生成",
                        color = colors.textTertiary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                if (message.status == MessageStatus.ERROR) {
                    Column(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.error.copy(alpha = 0.12f))
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("回复中断或连接失败", color = colors.error, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(message.errorMessage ?: "未知错误", color = colors.textSecondary, fontSize = 12.5.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "重试",
                                color = colors.error,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.card)
                                    .pressBounce { onRegenerate() }
                                    .padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                            Text(
                                text = "本次用模拟回复",
                                color = colors.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.selection)
                                    .pressBounce { onSwitchMockAndRetry() }
                                    .padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (message.status == MessageStatus.DONE || message.status == MessageStatus.STOPPED || message.status == MessageStatus.ERROR) {
                    Row(
                        modifier = Modifier.padding(top = 10.dp).reveal(lift = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        var justCopied by remember { mutableStateOf(false) }
                        ActionIcon(
                            icon = if (justCopied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                            desc = "复制",
                            tint = if (justCopied) colors.success else colors.textSecondary
                        ) {
                            clipboard.setText(AnnotatedString(message.content))
                            justCopied = true
                            onCopy("已复制到剪贴板")
                        }
                        LaunchedEffectCopyReset(justCopied) { justCopied = false }

                        val isSpeaking = speakingId == message.id
                        ActionIcon(
                            icon = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                            desc = if (isSpeaking) "停止朗读" else "朗读",
                            tint = if (isSpeaking) colors.accent else colors.textSecondary
                        ) {
                            if (isSpeaking) onStopSpeak() else onSpeak(message)
                        }

                        ActionIcon(
                            icon = Icons.Outlined.ThumbUp,
                            desc = "有帮助",
                            tint = if (message.feedback == 1) colors.accent else colors.textSecondary
                        ) { onFeedback(1) }

                        ActionIcon(
                            icon = Icons.Outlined.ThumbDown,
                            desc = "没帮助",
                            tint = if (message.feedback == -1) colors.accent else colors.textSecondary
                        ) { onFeedback(-1) }

                        if (isLastAssistant || message.status != MessageStatus.ERROR) {
                            ActionIcon(
                                icon = Icons.Outlined.Refresh,
                                desc = "重新生成",
                                tint = colors.textSecondary
                            ) { onRegenerate() }
                        }
                    }
                }
            }
        }
    }

    previewFile?.let { file ->
        FilePreviewDialog(attachment = file, onDismiss = { previewFile = null })
    }

    if (showContextSheet) {
        MessageContextSheet(
            message = message,
            onDismiss = { showContextSheet = false },
            onCopy = {
                clipboard.setText(AnnotatedString(message.content))
                showContextSheet = false
                onCopy("已复制到剪贴板")
            },
            onSelectText = {
                showContextSheet = false
                showTextSelection = true
            },
            onEdit = {
                showContextSheet = false
                showEditDialog = true
            },
            onRegenerate = {
                showContextSheet = false
                onRegenerate()
            },
            onSpeak = {
                showContextSheet = false
                onSpeak(message)
            },
            onShare = {
                showContextSheet = false
                onShareMessage(message)
            },
            onDelete = {
                showContextSheet = false
                onDelete()
            }
        )
    }

    if (showEditDialog) {
        var editedText by remember { mutableStateOf(message.content) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = colors.card,
            title = { Text("编辑消息", color = colors.textPrimary, fontSize = 18.sp) },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 8
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showEditDialog = false
                    onEditResend(editedText)
                }) { Text("保存并发送", color = colors.textPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("取消", color = colors.textSecondary) }
            }
        )
    }

    if (showTextSelection) {
        AlertDialog(
            onDismissRequest = { showTextSelection = false },
            containerColor = colors.card,
            title = { Text("选择文本", color = colors.textPrimary, fontSize = 16.sp) },
            text = {
                Box(modifier = Modifier.fillMaxWidth()) {
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(
                            text = message.content,
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            lineHeight = 22.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTextSelection = false }) { Text("完成", color = colors.textPrimary) }
            }
        )
    }
}

@Composable
private fun ActionIcon(icon: ImageVector, desc: String, tint: Color, onClick: () -> Unit) {
    val animatedTint by animateColorAsState(tint, tween(200), label = "actionTint")
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .pressBounce(pressedScale = 0.86f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = animatedTint, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun LaunchedEffectCopyReset(active: Boolean, onReset: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(active) {
        if (active) {
            kotlinx.coroutines.delay(1600)
            onReset()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageContextSheet(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onSelectText: () -> Unit,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onSpeak: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalChatColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
        scrimColor = colors.scrim,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = null
    ) {
        Column(modifier = Modifier.padding(bottom = 28.dp)) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .background(colors.handle)
            )
            SheetAction(Icons.Rounded.ContentCopy, "复制", onClick = onCopy)
            SheetAction(Icons.Rounded.ContentCopy, "选择文本", onClick = onSelectText)
            if (message.role == MessageRole.USER) {
                SheetAction(Icons.Rounded.Edit, "编辑", onClick = onEdit)
            }
            SheetAction(Icons.AutoMirrored.Rounded.VolumeUp, "朗读", onClick = onSpeak)
            if (message.role == MessageRole.ASSISTANT) {
                SheetAction(Icons.Rounded.Refresh, "重新生成", onClick = onRegenerate)
            }
            SheetAction(Icons.Rounded.Share, "分享", onClick = onShare)
            SheetAction(Icons.Rounded.Delete, "删除", tint = colors.error, onClick = onDelete)
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, tint: Color = LocalChatColors.current.textPrimary, onClick: () -> Unit) {
    val colors = LocalChatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (tint == colors.textPrimary) colors.accent else tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Text(label, color = tint, fontSize = 16.sp)
    }
}
