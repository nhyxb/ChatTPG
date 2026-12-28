package com.chatgpt.chattpg.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.ui.components.ComposerAttachmentTray
import com.chatgpt.chattpg.ui.components.floatingField
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.icons.micOutlineIcon
import com.chatgpt.chattpg.ui.theme.LocalChatColors

@Composable
fun ComposerSection(
    text: String,
    isGenerating: Boolean,
    pendingAttachments: List<Attachment>,
    importingCount: Int,
    uploads: Map<String, Int>,
    onRetry: (Attachment) -> Unit,
    enterToSend: Boolean,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttachAction: (AttachAction) -> Unit,
    onMicClick: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onPreviewAttachment: (Attachment) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val colors = LocalChatColors.current
    val keyboard = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }
    val waiting = importingCount > 0 || pendingAttachments.any { uploads[it.id] != 100 }
    val canSend = !waiting && (text.isNotBlank() || pendingAttachments.isNotEmpty())

    val cornerRadius by animateDpAsState(
        targetValue = if (text.length > 38 || text.contains("\n") || pendingAttachments.isNotEmpty()) 28.dp else 31.dp,
        animationSpec = tween(170),
        label = "composerCorner"
    )
    var menuOpen by remember { mutableStateOf(false) }
    // 用 TextFieldValue 维护光标位置，支持实体键盘 Shift+回车在光标处插入换行。
    var fieldValue by remember { mutableStateOf(TextFieldValue(text)) }
    var lastEnterSendMs by remember { mutableLongStateOf(0L) }
    fun sendFromEnter() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastEnterSendMs < 400L) return
        lastEnterSendMs = now
        onSend()
    }
    LaunchedEffect(text) {
        if (fieldValue.text != text) {
            fieldValue = fieldValue.copy(text = text, selection = TextRange(text.length))
        }
    }
    val plusRotation by animateFloatAsState(
        targetValue = if (menuOpen) 45f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 400f),
        label = "plusRotation"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        ComposerAttachmentTray(
            attachments = pendingAttachments,
            importingCount = importingCount,
            uploads = uploads,
            onRetry = onRetry,
            onRemove = onRemoveAttachment,
            onPreview = onPreviewAttachment
        )

        // 主输入胶囊
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .floatingField(isFocused, RoundedCornerShape(cornerRadius))
                .pressBounce(pressedScale = 1f) {
                    if (!isFocused) focusRequester.requestFocus()
                    keyboard?.show()
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // + 按钮
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .pressBounce { menuOpen = true }
                    .padding(6.dp)
                    .background(colors.selection, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AttachMenu(menuOpen, onDismiss = { menuOpen = false }, onSelect = onAttachAction)
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "添加附件或工具",
                    tint = colors.accent,
                    modifier = Modifier
                        .size(25.dp)
                        .graphicsLayer { rotationZ = plusRotation }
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
                    value = fieldValue,
                    onValueChange = { v ->
                        fieldValue = v
                        if (v.text != text) onTextChange(v.text)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { isFocused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            val enterKey = event.key == Key.Enter || event.key == Key.NumPadEnter
                            if (!enterKey) return@onPreviewKeyEvent false
                            when {
                                event.isShiftPressed && enterToSend -> {
                                    // 拦截 Shift+回车，防止输入法把带 ImeAction.Send 的回车当作发送。
                                    if (event.type == KeyEventType.KeyDown) {
                                        val raw = fieldValue.text
                                        val start = fieldValue.selection.start.coerceIn(0, raw.length)
                                        val end = fieldValue.selection.end.coerceIn(0, raw.length)
                                        val next = raw.substring(0, start) + "\n" + raw.substring(end)
                                        fieldValue = TextFieldValue(next, selection = TextRange(start + 1))
                                        onTextChange(next)
                                    }
                                    true
                                }
                                enterToSend && canSend && !event.isShiftPressed -> {
                                    // 回车直接发送（KeyDown 消费后不再插入换行，KeyUp 触发发送并做短时防重）。
                                    if (event.type == KeyEventType.KeyUp) sendFromEnter()
                                    true
                                }
                                else -> false
                            }
                        },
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
                        imeAction = if (enterToSend) ImeAction.Send else ImeAction.Default
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (canSend) sendFromEnter()
                        },
                        onDone = { keyboard?.hide() }
                    ),
                    decorationBox = { innerTextField ->
                        if (text.isEmpty()) {
                            Text(
                                text = "询问 ChatTPG",
                                color = colors.textSecondary,
                                fontSize = 18.sp,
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
                        waiting -> "waiting"
                        else -> "mic"
                    },
                    transitionSpec = {
                        (fadeIn(tween(130, 35)) + scaleIn(initialScale = 0.58f, animationSpec = spring(0.62f, 560f)))
                            .togetherWith(fadeOut(tween(95)) + scaleOut(targetScale = 0.82f, animationSpec = tween(105)))
                    },
                    label = "composerRightAction"
                ) { mode ->
                    when (mode) {
                        "waiting" -> Icon(Icons.Rounded.ArrowUpward, contentDescription = "等待附件上传", tint = colors.textTertiary)
                        "send" -> {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .pressBounce(onClick = onSend)
                                    .padding(6.dp)
                                    .background(colors.primaryButton, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowUpward,
                                    contentDescription = "发送",
                                    tint = Color.White,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        }
                        "stop" -> {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics { contentDescription = "停止生成" }
                                    .pressBounce(onClick = onStop)
                                    .padding(6.dp)
                                    .background(colors.primaryButton, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White)
                                )
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .pressBounce(onClick = onMicClick),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = remember { micOutlineIcon() },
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
    }
}
