package com.chatgpt.chattpg.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.R
import com.chatgpt.chattpg.ui.components.floatingField
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.icons.giftCustomIcon
import com.chatgpt.chattpg.ui.icons.usageChartIcon
import com.chatgpt.chattpg.ui.icons.voiceWaveIcon
import com.chatgpt.chattpg.ui.theme.LocalChatColors

data class SettingsEntry(
    val key: String,
    val title: String,
    val icon: ImageVector,
    val iconColor: Color,
    val subtitle: String? = null,
    val keywords: String
)

val AllSettingsEntries = listOf(
    SettingsEntry("general", "常规", Icons.Outlined.Settings, Color(0xFF737D8E), keywords = "general theme 主题 字体 语言 深色 浅色 传输"),
    SettingsEntry("usage", "用量与限额", Icons.Outlined.BarChart, Color(0xFF3F84EC), keywords = "usage limit 用量 限额 次数 配额"),
    SettingsEntry("notifications", "通知", Icons.Outlined.Notifications, Color(0xFFEB6E40), keywords = "notification 通知 推送 声音 震动"),
    SettingsEntry("voice", "语音", Icons.Outlined.AutoAwesome, Color(0xFF8860D5), keywords = "voice 语音 朗读 语速 音色 麦克风"), // 图标在渲染时替换为波纹图标
    SettingsEntry("wellbeing", "安全与身心健康", Icons.Outlined.Shield, Color(0xFF16A38C), keywords = "safety wellbeing 安全 身心健康 提醒"),
    SettingsEntry("account", "账户安全与登录", Icons.Outlined.Lock, Color(0xFF3978DA), keywords = "account login security 账户 登录 密码"),
    SettingsEntry("storage", "存储", Icons.Outlined.Storage, Color(0xFFDC8B1A), keywords = "storage cache 存储 缓存 清理"),
    SettingsEntry("privacy", "隐私中心", Icons.Outlined.VerifiedUser, Color(0xFF209664), keywords = "privacy 隐私 数据 训练"),
    SettingsEntry("data", "历史记录和数据", Icons.Outlined.History, Color(0xFF6974CF), keywords = "history data export 历史 记录 数据 导出 删除"),
    SettingsEntry("transport", "服务端同步", Icons.Outlined.Bolt, Color(0xFF288EA9), keywords = "transport websocket webhook astrbot http 长轮询 接口 api")
)

@Composable
fun SettingsHomeScreen(
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val colors = LocalChatColors.current
    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    var showAbout by remember { mutableStateOf(false) }

    // 与参考图一致：顶部账户卡片滚到只剩底部一小条圆弧露出（避开文字区域）
    val initialOffsetPx = with(LocalDensity.current) { 88.dp.roundToPx() }

    val filteredEntries = remember(query) {
        if (query.isBlank()) AllSettingsEntries
        else AllSettingsEntries.filter {
            it.title.contains(query, ignoreCase = true) || it.keywords.contains(query, ignoreCase = true)
        }
    }
    val showCustomCard = query.isBlank() || "自定义 ChatTPG 个性 记忆 插件 persona custom".contains(query, ignoreCase = true) ||
        "自定义 ChatTPG".contains(query, ignoreCase = true)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SettingsTopBar(
                title = "设置",
                onBack = onBack,
                onInfo = { showAbout = true }
            )

            LazyColumn(
                state = rememberLazyListState(
                    initialFirstVisibleItemIndex = 0,
                    initialFirstVisibleItemScrollOffset = initialOffsetPx
                ),
                userScrollEnabled = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 0.dp,
                    bottom = 128.dp
                )
            ) {
                // 顶部账户资料卡（向上滑动可完整查看）
                item(key = "profile_card") {
                    SettingsGroupCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDetail("account") }
                                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 36.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(colors.selection),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Person, contentDescription = null, tint = colors.accent)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("ChatTPG", color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                                Text("会话、附件和设置自动同步至服务端", color = colors.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }

                // 自定义 ChatTPG 独立圆角大卡
                if (showCustomCard) {
                    item(key = "custom_card") {
                        SettingsGroupCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressBounce(pressedScale = 0.985f) { onOpenDetail("customize") }
                                    .padding(horizontal = 20.dp, vertical = 22.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingIcon(
                                    remember { giftCustomIcon() }, Color(0xFF8557D9), Modifier.size(31.dp)
                                )
                                Spacer(Modifier.width(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "自定义 ChatTPG",
                                        color = colors.textPrimary,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Text(
                                        text = "个性、记忆、插件等",
                                        color = colors.textSecondary,
                                        fontSize = 15.sp
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(28.dp))
                    }
                }

                // 分组设置列表（不包含 Codex）
                item(key = "main_group") {
                    SettingsGroupCard {
                        filteredEntries.forEachIndexed { index, entry ->
                            SettingRow(
                                icon = when (entry.key) {
                                    "voice" -> remember { voiceWaveIcon() }
                                    "usage" -> remember { usageChartIcon() }
                                    else -> entry.icon
                                },
                                iconColor = entry.iconColor,
                                title = entry.title,
                                subtitle = entry.subtitle,
                                showChevron = true,
                                showDivider = index < filteredEntries.lastIndex,
                                onClick = { onOpenDetail(entry.key) }
                            )
                        }
                    }
                }

                if (filteredEntries.isEmpty() && !showCustomCard) {
                    item(key = "no_result") {
                        Text(
                            text = "没有找到与「$query」相关的设置项",
                            color = colors.textSecondary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                        )
                    }
                }
            }
        }

        // Keep the scrolling list from showing through the floating search field and gesture bar.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().height(132.dp)
                .background(
                    Brush.verticalGradient(
                        0f to colors.background.copy(alpha = 0f),
                        0.38f to colors.background,
                        1f to colors.background
                    )
                )
        )

        // 底部悬浮「搜索设置」胶囊
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .height(64.dp)
                .floatingField(searchFocused)
                .pressBounce(pressedScale = 1f) {
                    searchFocus.requestFocus()
                    keyboard?.show()
                }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                ImageVector.vectorResource(R.drawable.oui_des_ic_ab_search),
                contentDescription = "搜索",
                tint = if (searchFocused) colors.accent else colors.textPrimary,
                modifier = Modifier.size(27.dp)
            )
            Spacer(Modifier.width(16.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = if (query.isEmpty() && !searchFocused) Alignment.Center else Alignment.CenterStart
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFocus)
                        .onFocusChanged { searchFocused = it.isFocused },
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        textAlign = if (query.isEmpty() && !searchFocused) TextAlign.Center else TextAlign.Start
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                "搜索设置",
                                color = colors.textSecondary,
                                fontSize = 18.sp,
                                textAlign = if (!searchFocused) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        inner()
                    }
                )
            }
            Spacer(Modifier.width(10.dp))
            if (query.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "清空搜索",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .pressBounce {
                            query = ""
                            keyboard?.hide()
                        }
                        .padding(2.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .pressBounce {
                            searchFocus.requestFocus()
                            keyboard?.show()
                            onToast("请直接输入关键词筛选设置项")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "语音搜索设置", tint = colors.textPrimary, modifier = Modifier.size(26.dp))
                }
            }
        }
    }

    if (showAbout) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showAbout = false },
            containerColor = colors.card,
            title = { Text("关于 ChatTPG", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "版本 1.1.0\n\n" +
                        "ChatTPG 原生客户端。\n\n" +
                        "通过服务端 WebUI 可接入 WebSocket、Webhook、HTTP 长轮询或 AstrBot API。",
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showAbout = false }) {
                    Text("知道了", color = colors.accent)
                }
            }
        )
    }
}
