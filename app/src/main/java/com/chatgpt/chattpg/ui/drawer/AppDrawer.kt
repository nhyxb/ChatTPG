package com.chatgpt.chattpg.ui.drawer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.R
import com.chatgpt.chattpg.data.model.Conversation
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.icons.composePencilIcon
import com.chatgpt.chattpg.ui.icons.fourCirclesIcon
import com.chatgpt.chattpg.ui.icons.homeRoundedIcon
import com.chatgpt.chattpg.ui.more.searchChats
import com.chatgpt.chattpg.ui.theme.LocalChatColors

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AppDrawerContent(
    conversations: List<Conversation>,
    activeConversationId: String?,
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
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    var menuFor by remember { mutableStateOf<Conversation?>(null) }
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }

    val filtered = remember(conversations, query) { conversations.searchChats(query) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.drawer)
            .statusBarsPadding()
            .imePadding()
    ) {
        AnimatedVisibility(
            visible = !searchOpen,
            enter = expandVertically(tween(200)) + fadeIn(tween(140, 45)),
            exit = shrinkVertically(tween(175)) + fadeOut(tween(105))
        ) {
            Column {
                Spacer(Modifier.height(42.dp))

                // 顶部导航：主页、更多（按要求不包含 Dot / 瑟琳薇娅）
                DrawerNavRow(
                    label = "主页",
                    icon = remember { homeRoundedIcon() },
                    onClick = onHome
                )
                Spacer(Modifier.height(4.dp))
                DrawerNavRow(
                    label = "更多",
                    icon = remember { fourCirclesIcon() },
                    onClick = onMore
                )
            }
        }

        // 「聊天」标题与可选搜索框
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 24.dp, top = 32.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "聊天",
                color = colors.textSecondary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (searchOpen) {
                Text(
                    text = "收起",
                    color = colors.accent,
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
            enter = expandVertically(tween(175)) + fadeIn(tween(135, 40)),
            exit = shrinkVertically(tween(155)) + fadeOut(tween(105))
        ) {
            LaunchedEffect(Unit) {
                searchFocus.requestFocus()
                keyboard?.show()
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(CircleShape)
                    .background(colors.inset)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(ImageVector.vectorResource(R.drawable.oui_des_ic_ab_search), contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f).focusRequester(searchFocus),
                    singleLine = true,
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 15.sp),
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 4.dp, bottom = 16.dp)
        ) {
            items(filtered, key = { it.id }) { conv ->
                val isActive = conv.id == activeConversationId
                // Only allocate a popup transition for a row that has been long-pressed.
                var menuCreated by remember { mutableStateOf(false) }
                Box(modifier = Modifier.animateItem().fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 1.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isActive) colors.drawerSelection else Color.Transparent)
                            .combinedClickable(
                                onClick = { onSelectConversation(conv.id) },
                                onLongClick = {
                                    menuCreated = true
                                    menuFor = conv
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = conv.title,
                            color = if (isActive) colors.accent else colors.textPrimary,
                            fontSize = 19.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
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

                    if (menuCreated) DropdownMenu(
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
                            text = { Text("删除", color = colors.error) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = colors.error) },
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
                            listOf(colors.drawer.copy(alpha = 0f), colors.drawer)
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
            Row(
                modifier = Modifier
                    .height(58.dp)
                    .clip(CircleShape)
                    .background(colors.primaryButton)
                    .pressBounce(onClick = onNewChat)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = remember { composePencilIcon(Color.White) },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "新建",
                    color = Color.White,
                    fontSize = 18.sp,
                    maxLines = 1,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .height(58.dp)
                    .clip(CircleShape)
                    .background(colors.inset)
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
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(ImageVector.vectorResource(R.drawable.oui_des_ic_ab_search), contentDescription = "搜索聊天", tint = if (searchOpen) colors.accent else colors.textPrimary, modifier = Modifier.size(25.dp))
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .pressBounce(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = colors.textPrimary, modifier = Modifier.size(25.dp))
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
                }) { Text("保存", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("取消", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun DrawerNavRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val colors = LocalChatColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(30.dp)
        )
        Spacer(Modifier.width(22.dp))
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
