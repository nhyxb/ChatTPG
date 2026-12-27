package com.chatgpt.chattpg.ui.chat

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.unit.DpOffset
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.rememberRevealTimeline
import com.chatgpt.chattpg.ui.theme.reveal

enum class AttachAction(val title: String, val icon: ImageVector) {
    CAMERA("拍照", Icons.Rounded.PhotoCamera),
    PHOTOS("照片", Icons.Rounded.PhotoLibrary),
    FILES("文件", Icons.Rounded.AttachFile),
    PLUGINS("插件", Icons.Rounded.Extension)
}

@Composable
internal fun AttachMenu(expanded: Boolean, onDismiss: () -> Unit, onSelect: (AttachAction) -> Unit) {
    val colors = LocalChatColors.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(256.dp),
        offset = DpOffset((-12).dp, 36.dp),
        shape = RoundedCornerShape(30.dp),
        containerColor = colors.composer,
        border = BorderStroke(1.dp, colors.border)
    ) {
        val timeline = rememberRevealTimeline(lastDelay = 26 * AttachAction.entries.lastIndex)
        AttachAction.entries.forEachIndexed { index, action ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .reveal(delay = 26 * index, lift = 8.dp, timeline = timeline)
                    .pressBounce(pressedScale = 0.97f) {
                        onDismiss()
                        onSelect(action)
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(44.dp).background(colors.inset, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(action.icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text(action.title, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginBottomSheet(
    onDismiss: () -> Unit,
    onAddSampleImages: () -> Unit,
    onAddSingleSampleImage: () -> Unit,
    onAddSampleFiles: () -> Unit,
    onPromptSelected: (String) -> Unit
) {
    val colors = LocalChatColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.card,
        scrimColor = colors.scrim,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = null
    ) {
        Column(modifier = Modifier.padding(bottom = 30.dp)) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .background(colors.handle)
            )
            Text(
                "插件", color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
            )
            SheetRow(
                icon = Icons.Rounded.PhotoLibrary,
                title = "添加多张示例图片",
                onClick = { onDismiss(); onAddSampleImages() }
            )
            SheetRow(
                icon = Icons.Rounded.Description,
                title = "添加示例文档",
                subtitle = "Markdown 旅行计划与 Kotlin 代码文件，可预览",
                onClick = { onDismiss(); onAddSampleFiles() }
            )
            SheetRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "添加单张「夜雨猫咪」插画",
                subtitle = "本地程序化绘制 PNG，支持全屏缩放与保存相册",
                onClick = { onDismiss(); onAddSingleSampleImage() }
            )

            Spacer(Modifier.height(8.dp))
            Text(
                "试试这些话题（点击直接发送）",
                color = colors.textTertiary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
            )
            val starters = listOf(
                "帮我写一份圣诞节礼物清单",
                "用 Kotlin 写一个 Compose 流式状态示例",
                "Markdown 排版能力展示",
                "生成夜雨猫咪图片"
            )
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                starters.forEach { prompt ->
                    Text(
                        text = prompt,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.inset)
                            .pressBounce {
                                onDismiss()
                                onPromptSelected(prompt)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = LocalChatColors.current.textPrimary,
    onClick: () -> Unit
) {
    val colors = LocalChatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = if (subtitle != null) 13.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.selection),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = tint, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = colors.textSecondary, fontSize = 12.5.sp)
            }
        }
    }
}
