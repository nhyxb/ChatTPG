package com.chatgpt.chattpg.ui.drawer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.data.model.Conversation
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.icons.composePencilIcon
import com.chatgpt.chattpg.ui.icons.fourCirclesIcon
import com.chatgpt.chattpg.ui.icons.homeRoundedIcon
import com.chatgpt.chattpg.ui.theme.LocalChatColors

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AppDrawerContent(
    conversations: List<Conversation>,
    activeConversationId: String?,
    openSearchInitially: Boolean,
    onHome: () -> Unit,
    onMore: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onRename: (String, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onDelete: (String) -> Unit,
    onShare: (Conversation) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalChatColors.current
    var searchOpen by remember { mutableStateOf(openSearchInitially) }
    var query by remember { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    var menuFor by remember { mutableStateOf<Conversation?>(null) }
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }

    LaunchedEffect(openSearchInitially) {
        if (openSearchInitially) {
            searchOpen = true
            kotlinx.coroutines.delay(250)
            searchFocus.requestFocus()
            keyboard?.show()
        }
    }

    val filtered = remember(conversations, query) {
        val list = conversations.filter { !it.archived }.sortedWith(
            compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt }
        )
        if (query.isBlank()) list else list.filter { conv ->
            conv.title.contains(query, ignoreCase = true) ||
                conv.messages.any { it.content.contains(query, ignoreCase = true) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF1B1B1E), Color(0xFF101012), Color(0xFF0A0A0C))
                )
            )
            .statusBarsPadding()
    ) {
        Spacer(Modifier.height(54.dp))

        // 顶部导航：主页、更多（按要求不包含 Dot / 瑟琳薇娅）
        DrawerNavRow(
            label = "主页",
            icon = homeRoundedIcon(Color.White, filled = false),
            onClick = onHome
        )
        Spacer(Modifier.height(4.dp))
        DrawerNavRow(
            label = "更多",
            icon = fourCirclesIcon(Color.White),
            onClick = onMore
        )

        // 「聊天」标题与可选搜索框
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 24.dp, top = 32.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "聊天",
                color = Color(0xFFE0E0E2),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (searchOpen) {
                Text(
                    text = "收起",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .pressBounce {
                            searchOpen = false
                            query = ""
                            keyboard?.hide()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = searchOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF232326))
                    .border(1.dp, Color(0xFF333338), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f).focusRequester(searchFocus),
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accent),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("搜索聊天标题或内容", color = colors.textTertiary, fontSize = 14.sp)
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp).clickable { query = "" }
                    )
                }
            }
        }

        // 历史会话列表
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 4.dp, bottom = 110.dp)
        ) {
            items(filtered, key = { it.id }) { conv ->
                val isActive = conv.id == activeConversationId
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 1.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isActive) Color(0xFF232327) else Color.Transparent)
                            .combinedClickable(
                                onClick = { onSelectConversation(conv.id) },
                                onLongClick = { menuFor = conv }
                            )
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = conv.title,
                            color = Color(0xFFF2F2F4),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (conv.pinned) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = "已置顶",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuFor?.id == conv.id,
                        onDismissRequest = { menuFor = null },
                        modifier = Modifier.background(colors.card)
                    ) {
                        DropdownMenuItem(
                            text = { Text("重命名", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.textPrimary) },
                            onClick = { val target = menuFor; menuFor = null; renameTarget = target }
                        )
                        DropdownMenuItem(
                            text = { Text(if (conv.pinned) "取消置顶" else "置顶聊天", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, tint = colors.textPrimary) },
                            onClick = { menuFor = null; onTogglePin(conv.id) }
                        )
                        DropdownMenuItem(
                            text = { Text("分享", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.textPrimary) },
                            onClick = { menuFor = null; onShare(conv) }
                        )
                        DropdownMenuItem(
                            text = { Text("删除", color = Color(0xFFFF6B6B)) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color(0xFFFF6B6B)) },
                            onClick = { menuFor = null; onDelete(conv.id) }
                        )
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    Text(
                        text = if (query.isBlank()) "还没有聊天记录\n在下方点击「新建」开始对话吧" else "没有找到与「$query」相关的聊天",
                        color = colors.textSecondary,
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp)
                    )
                }
            }
        }

        // 底部悬浮：渐变淡出遮罩 + 左侧蓝色「新建」胶囊 + 右侧「搜索 / 设置」胶囊
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x000B0B0D), Color(0xF50B0B0D), Color(0xFF0B0B0D)),
                            startY = 0f,
                            endY = 85f
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
            Row(
                modifier = Modifier
                    .height(58.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .pressBounce(onClick = onNewChat)
                    .padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = composePencilIcon(Color.White),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "新建",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .height(58.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF262629))
                    .border(1.dp, Color(0xFF3A3A3E), CircleShape)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .pressBounce {
                            if (searchOpen) {
                                searchOpen = false
                                query = ""
                                keyboard?.hide()
                            } else {
                                searchOpen = true
                                searchFocus.requestFocus()
                                keyboard?.show()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "搜索聊天", tint = Color.White, modifier = Modifier.size(25.dp))
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .pressBounce(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = Color.White, modifier = Modifier.size(25.dp))
                }
            }
            }
        }
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = colors.card,
            title = { Text("重命名聊天", color = colors.textPrimary, fontSize = 18.sp) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(target.id, text)
                    renameTarget = null
                }) { Text("保存", color = colors.textPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("取消", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun DrawerNavRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(30.dp)
        )
        Spacer(Modifier.width(22.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Normal
        )
    }
}
