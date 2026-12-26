package com.chatgpt.chattpg.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.data.SampleMedia
import com.chatgpt.chattpg.data.model.AppSettings
import com.chatgpt.chattpg.ui.chat.ChatUiState
import com.chatgpt.chattpg.ui.chat.ChatViewModel
import com.chatgpt.chattpg.ui.components.ShimmerText
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WellbeingPage(settings: AppSettings, update: (AppSettings) -> Unit, onBack: () -> Unit) {
    DetailScaffold(title = "安全与身心健康", onBack = onBack) {
        SettingsSectionLabel("使用习惯")
        SettingsGroupCard {
            SettingSwitchRow(
                title = "健康使用提醒",
                subtitle = "长时间连续对话后温馨提醒你休息与活动",
                checked = settings.wellBeingReminder,
                onCheckedChange = { update(settings.copy(wellBeingReminder = it)) },
                showDivider = false
            )
        }
        Spacer(Modifier.height(18.dp))
        SettingsGroupCard {
            SettingRow(
                icon = Icons.Outlined.Info,
                title = "安全与负责任使用",
                subtitle = "模拟回复仅用于前端功能演示，不应作为医疗、法律或金融专业建议。",
                showChevron = false,
                onClick = {}
            )
        }
    }
}

@Composable
fun AccountPage(settings: AppSettings, update: (AppSettings) -> Unit, onBack: () -> Unit, onToast: (String) -> Unit) {
    var nickname by remember(settings.persona.nickname) { mutableStateOf(settings.persona.nickname) }
    DetailScaffold(title = "账户安全与登录", onBack = onBack) {
        SettingsGroupCard {
            Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(52.dp).clip(CircleShape).background(LocalChatColors.current.composer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Person, contentDescription = null, tint = LocalChatColors.current.textPrimary, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(if (nickname.isBlank()) "ChatTPG" else nickname, color = LocalChatColors.current.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Text("与同一服务端的设备共享资料", color = LocalChatColors.current.textSecondary, fontSize = 13.sp)
                }
            }
        }
        SettingsSectionLabel("个人资料")
        SettingsGroupCard {
            Column(modifier = Modifier.padding(20.dp)) {
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("显示昵称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = {
                    update(settings.copy(persona = settings.persona.copy(nickname = nickname.trim())))
                    onToast("昵称已保存")
                }) {
                    Text("保存昵称", color = LocalChatColors.current.accent, fontSize = 15.sp)
                }
            }
        }
        SettingsSectionLabel("安全说明")
        SettingsGroupCard {
            SettingRow(
                title = "访问权限",
                subtitle = "当前为单一共享空间，访问令牌由部署者配置",
                showChevron = false,
                onClick = { onToast("客户端令牌在构建时写入，上游密钥由服务端保存") }
            )
        }
    }
}

@Composable
fun StoragePage(onBack: () -> Unit, onToast: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var cacheBytes by remember { mutableStateOf(0L) }
    var mediaBytes by remember { mutableStateOf(0L) }

    LaunchedEffect(refresh) {
        withContext(Dispatchers.IO) {
            cacheBytes = SampleMedia.cacheDirUsageBytes(context)
            mediaBytes = SampleMedia.storageUsageBytes()
        }
    }

    DetailScaffold(title = "存储", onBack = onBack) {
        SettingsSectionLabel("本机占用")
        SettingsGroupCard {
            SettingRow(
                title = "附件与示例插画",
                subtitle = "包括已同步到本机的文件、导入的附件与示例插画",
                showChevron = false,
                showDivider = true,
                trailing = { Text(SampleMedia.formatSize(mediaBytes), color = LocalChatColors.current.textSecondary, fontSize = 14.sp) },
                onClick = {}
            )
            SettingRow(
                title = "临时缓存",
                subtitle = "图片解码缓存与临时文件，清理不会影响聊天记录",
                showChevron = false,
                showDivider = false,
                trailing = { Text(SampleMedia.formatSize(cacheBytes), color = LocalChatColors.current.textSecondary, fontSize = 14.sp) },
                onClick = {}
            )
        }
        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(LocalChatColors.current.card)
                .border(1.dp, LocalChatColors.current.border, CircleShape)
                .pressBounce {
                    scope.launch(Dispatchers.IO) {
                        val freed = SampleMedia.clearAppCache(context)
                        withContext(Dispatchers.Main) {
                            refresh++
                            onToast("已清理临时缓存 ${SampleMedia.formatSize(freed)}")
                        }
                    }
                }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("清理临时缓存", color = LocalChatColors.current.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun PrivacyPage(settings: AppSettings, update: (AppSettings) -> Unit, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    DetailScaffold(title = "隐私中心", onBack = onBack) {
        SettingsGroupCard {
            SettingSwitchRow(
                title = "改进模型（数据共享开关）",
                subtitle = "仅保存偏好，不会关闭会话同步或上游请求",
                checked = settings.improveModel,
                onCheckedChange = { update(settings.copy(improveModel = it)) }
            )
            SettingSwitchRow(
                title = "拒绝用于训练",
                subtitle = "仅记录偏好。请向上游服务确认数据使用政策",
                checked = settings.trainingOptOut,
                onCheckedChange = { update(settings.copy(trainingOptOut = it)) },
                showDivider = false
            )
        }
        Spacer(Modifier.height(18.dp))
        SettingsGroupCard {
            SettingRow(
                title = "管理历史记录和数据",
                subtitle = "导出对话、恢复示例或删除全部历史",
                onClick = { onNavigate("data") }
            )
        }
    }
}

@Composable
fun DataPage(
    conversationCount: Int,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
    onShareExport: () -> Unit,
    onRestoreSamples: () -> Unit,
    onClearAll: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    DetailScaffold(title = "历史记录和数据", onBack = onBack) {
        SettingsGroupCard {
            SettingRow(
                title = "当前会话数量",
                subtitle = "包含已同步和等待同步的会话",
                showChevron = false,
                showDivider = true,
                trailing = { Text("$conversationCount 个", color = LocalChatColors.current.textSecondary, fontSize = 15.sp) }
            )
            SettingRow(
                title = "导出聊天记录",
                subtitle = "通过系统分享面板导出为 Markdown 文本",
                showDivider = true,
                onClick = onShareExport
            )
            SettingRow(
                title = "恢复内置示例会话",
                subtitle = "保留已有会话，补充缺少的示例并同步至服务端",
                showDivider = true,
                onClick = { onRestoreSamples(); onToast("已恢复内置示例会话") }
            )
            SettingRow(
                title = "删除所有聊天",
                subtitle = "同步后将清空所有设备的历史会话",
                showChevron = false,
                showDivider = false,
                onClick = { confirmClear = true }
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = LocalChatColors.current.card,
            title = { Text("删除所有聊天？", color = LocalChatColors.current.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("将永久删除本机和服务端的历史记录，并同步至其他设备。", color = LocalChatColors.current.textSecondary) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearAll() }) {
                    Text("确认删除", color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消", color = LocalChatColors.current.textSecondary) }
            }
        )
    }
}

@Composable
fun TransportPage(
    state: ChatUiState,
    vm: ChatViewModel,
    onBack: () -> Unit,
    onToast: (String) -> Unit
) {
    val colors = LocalChatColors.current
    val status = state.transportStatus
    DetailScaffold(title = "服务端同步", onBack = onBack) {
        SettingsGroupCard {
            SettingRow(title = status?.label ?: "正在同步", subtitle = status?.detail ?: "正在连接 ChatTPG 服务端",
                showChevron = false, showDivider = true)
            SettingRow(title = if (state.transportTesting) "正在同步…" else "立即同步", showChevron = false,
                onClick = { vm.syncNow() })
        }
        Spacer(Modifier.height(18.dp))
        Text("会话、已发送的附件、个人资料、用量与设置会自动同步。同一服务端的设备共享这些数据。离线修改会保留在本机，恢复连接后自动重试。",
            color = colors.textSecondary, fontSize = 14.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(12.dp))
        Text("服务端地址在编译时固定。请通过服务端 WebUI 管理上游协议和密钥。",
            color = colors.textSecondary, fontSize = 14.sp, lineHeight = 21.sp)
    }
}
