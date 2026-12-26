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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import com.chatgpt.chattpg.data.model.BuiltInModels
import com.chatgpt.chattpg.ui.components.OneUiCheck
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.rememberRevealTimeline
import com.chatgpt.chattpg.ui.theme.reveal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachBottomSheet(
    onDismiss: () -> Unit,
    onPickImages: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFiles: () -> Unit,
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val actions = listOf(
                    Triple("相册", Icons.Rounded.PhotoLibrary, onPickImages),
                    Triple("拍照", Icons.Rounded.PhotoCamera, onTakePhoto),
                    Triple("文件", Icons.Rounded.Description, onPickFiles),
                    Triple("示例图", Icons.Rounded.AutoAwesome, onAddSampleImages)
                )
                val timeline = rememberRevealTimeline(lastDelay = 50 + 26 * actions.lastIndex)
                actions.forEachIndexed { index, (label, icon, cb) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .reveal(delay = 50 + 26 * index, lift = 18.dp, timeline = timeline)
                            .pressBounce(onClick = { onDismiss(); cb() })
                            .clip(RoundedCornerShape(21.dp))
                            .background(colors.inset)
                            .padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(icon, contentDescription = label, tint = colors.accent, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(label, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelBottomSheet(
    selectedName: String,
    transportLabel: String,
    onSelect: (String) -> Unit,
    onOpenTransport: () -> Unit,
    onDismiss: () -> Unit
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
            Text(
                "选择模型",
                color = colors.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
            )
            BuiltInModels.forEach { model ->
                val selected = model.name == selectedName
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressBounce(pressedScale = 0.98f) {
                            onSelect(model.name)
                            onDismiss()
                        }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                model.name, color = if (selected) colors.accent else colors.textPrimary,
                                fontSize = 17.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                            if (model.badge.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    model.badge,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(colors.inset)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(model.subtitle, color = colors.textSecondary, fontSize = 13.sp)
                    }
                    if (selected) {
                        OneUiCheck()
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.divider).padding(vertical = 8.dp))
            SheetRow(
                icon = Icons.Rounded.Bolt,
                title = "服务端：$transportLabel",
                subtitle = "查看同步状态",
                onClick = { onDismiss(); onOpenTransport() }
            )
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
