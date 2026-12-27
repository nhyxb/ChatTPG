package com.chatgpt.chattpg.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.InsertDriveFile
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.chatgpt.chattpg.data.SampleMedia
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.AttachmentKind
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.reveal

@Composable
fun MessageAttachments(
    attachments: List<Attachment>,
    onImageClick: (List<Attachment>, Int) -> Unit,
    onFileClick: (Attachment) -> Unit,
    modifier: Modifier = Modifier
) {
    val images = attachments.filter { it.kind == AttachmentKind.IMAGE }
    val files = attachments.filter { it.kind != AttachmentKind.IMAGE }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (images.isNotEmpty()) {
            if (images.size == 1) {
                ChatImage(images.first(), single = true) { onImageClick(images, 0) }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(images, key = { it.id }) { img ->
                        ChatImage(img, single = false) { onImageClick(images, images.indexOf(img)) }
                    }
                }
            }
        }
        files.forEach { file ->
            FileAttachmentCard(attachment = file, onClick = { onFileClick(file) })
        }
    }
}

@Composable
private fun ChatImage(image: Attachment, single: Boolean, onOpen: () -> Unit) {
    val save = rememberImageSaver()
    val shape = RoundedCornerShape(18.dp)
    var ratio by remember(image.uri) { mutableStateOf(1f) }
    Box(
        Modifier.widthIn(max = if (single) 272.dp else 196.dp)
            .heightIn(max = if (single) 320.dp else 196.dp)
            .aspectRatio(ratio)
            .clip(shape)
            .border(1.dp, LocalChatColors.current.border, shape)
            .clickable(onClick = onOpen)
    ) {
        AsyncImage(
            model = image.uri,
            contentDescription = image.name,
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                val drawable = state.result.drawable
                if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                    ratio = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
                }
            },
            modifier = Modifier.matchParentSize()
        )
        IconButton(onClick = { save(image) }, modifier = Modifier.align(Alignment.BottomEnd)) {
            Box(Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Download, contentDescription = "保存图片", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
fun FileAttachmentCard(attachment: Attachment, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalChatColors.current
    Row(
        modifier = modifier
            .widthIn(min = 200.dp, max = 286.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val icon = when {
            attachment.name.endsWith(".kt") || attachment.name.endsWith(".py") || attachment.name.endsWith(".js") -> Icons.Rounded.Code
            attachment.name.endsWith(".md") || attachment.name.endsWith(".txt") -> Icons.Rounded.Description
            else -> Icons.Rounded.InsertDriveFile
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.selection),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = attachment.name,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val ext = attachment.name.substringAfterLast('.', "").uppercase()
            Text(
                text = listOf(ext, SampleMedia.formatSize(attachment.sizeBytes)).filter { it.isNotEmpty() }.joinToString(" · "),
                color = colors.textTertiary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun ComposerAttachmentTray(
    attachments: List<Attachment>,
    importingCount: Int,
    uploads: Map<String, Int>,
    onRetry: (Attachment) -> Unit,
    onRemove: (String) -> Unit,
    onPreview: (Attachment) -> Unit
) {
    if (attachments.isEmpty() && importingCount == 0) return
    val colors = LocalChatColors.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        items(attachments, key = { it.id }) { att ->
            Column(Modifier.animateItem()) {
            Box(
                modifier = Modifier
                    .height(78.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.composer)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    .clickable { onPreview(att) }
                    .padding(if (att.kind == AttachmentKind.IMAGE) 0.dp else 10.dp)
            ) {
                if (att.kind == AttachmentKind.IMAGE) {
                    AsyncImage(
                        model = att.uri,
                        contentDescription = att.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 112.dp, height = 78.dp)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .padding(start = 10.dp, end = 28.dp)
                            .height(78.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.width(104.dp)) {
                            Text(att.name, color = colors.textPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(3.dp))
                            Text(SampleMedia.formatSize(att.sizeBytes), color = colors.textTertiary, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.background.copy(alpha = 0.85f))
                        .clickable { onRemove(att.id) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "移除附件", tint = colors.textPrimary, modifier = Modifier.size(14.dp))
                }
            }
            val progress = uploads[att.id] ?: 0
            Text(
                when (progress) {
                    -1 -> "上传失败 · 重试"
                    100 -> "已上传"
                    else -> "上传中 $progress%"
                },
                color = if (progress < 0) colors.textPrimary else colors.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier.clickable(enabled = progress < 0) { onRetry(att) }.padding(4.dp)
            )
            }
        }
        if (importingCount > 0) {
            item {
                Box(
                    modifier = Modifier
                        .height(78.dp)
                        .width(92.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.composer)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    ShimmerText("导入中…", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun FilePreviewDialog(attachment: Attachment, onDismiss: () -> Unit) {
    val colors = LocalChatColors.current
    var showMarkdown by remember { mutableStateOf(false) }
    val content = remember(attachment.uri) { SampleMedia.readTextPreview(attachment.uri) }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .reveal()
                .clip(RoundedCornerShape(26.dp))
                .background(colors.card)
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(attachment.name, color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${attachment.mimeType} · ${SampleMedia.formatSize(attachment.sizeBytes)}", color = colors.textSecondary, fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.inset)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            if (attachment.name.endsWith(".md") && content != null) {
                RoundedTabs(
                    options = listOf("渲染预览", "原文"),
                    selectedIndex = if (showMarkdown) 1 else 0,
                    onSelect = { showMarkdown = it == 1 }
                )
                Spacer(Modifier.height(10.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.background)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                when {
                    content == null -> Text("该文件类型暂不支持文本预览\n\n${attachment.name}", color = colors.textSecondary, fontSize = 14.sp)
                    attachment.name.endsWith(".md") && !showMarkdown -> MarkdownContent(markdown = content, fontSizeSp = 14f)
                    else -> Text(content, color = colors.textPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}
