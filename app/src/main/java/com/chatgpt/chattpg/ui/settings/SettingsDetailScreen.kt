package com.chatgpt.chattpg.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.data.model.AppSettings
import com.chatgpt.chattpg.data.model.BuiltInModels
import com.chatgpt.chattpg.data.model.ThemeMode
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.theme.LocalChatColors

@Composable
fun SettingsDetailScreen(
    route: String,
    state: com.chatgpt.chattpg.ui.chat.ChatUiState,
    vm: com.chatgpt.chattpg.ui.chat.ChatViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    onToast: (String) -> Unit,
    onPreviewVoice: () -> Unit,
    onShareExport: () -> Unit
) {
    val settings = state.settings
    val update = { s: AppSettings -> vm.updateSettings(s) }

    when (route) {
        "customize" -> CustomizePage(settings, update, onBack, onToast)
        "general" -> GeneralPage(settings, update, onBack)
        "usage" -> UsagePage(state.usageCountToday, onBack, onToast)
        "notifications" -> NotificationsPage(settings, update, onBack)
        "voice" -> VoiceSettingsPage(settings, update, onBack, onPreviewVoice)
        "wellbeing" -> WellbeingPage(settings, update, onBack)
        "account" -> AccountPage(settings, update, onBack, onToast)
        "storage" -> StoragePage(onBack, onToast)
        "privacy" -> PrivacyPage(settings, update, onBack, onNavigate)
        "data" -> DataPage(state.conversations.size, onBack, onToast, onShareExport, vm::restoreSampleConversations, vm::clearAllHistory)
        "transport" -> TransportPage(state, vm, onBack, onToast)
        else -> {
            DetailScaffold(title = "设置", onBack = onBack) {
                Text("页面不存在", color = LocalChatColors.current.textSecondary)
            }
        }
    }
}

@Composable
fun DetailScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = LocalChatColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        SettingsTopBar(title = title, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 44.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun CustomizePage(
    settings: AppSettings,
    update: (AppSettings) -> Unit,
    onBack: () -> Unit,
    onToast: (String) -> Unit
) {
    val persona = settings.persona
    var nickname by remember(persona.nickname) { mutableStateOf(persona.nickname) }
    var occupation by remember(persona.occupation) { mutableStateOf(persona.occupation) }
    var instructions by remember(persona.customInstructions) { mutableStateOf(persona.customInstructions) }

    DetailScaffold(title = "自定义 ChatTPG", onBack = onBack) {
        SettingsSectionLabel("基础个性与资料")
        SettingsGroupCard {
            val personalities = listOf("default", "concise", "witty", "empathetic")
            val labels = listOf("默认", "简洁", "幽默", "温暖")
            SettingChoiceRow(
                title = "个性风格",
                options = labels,
                selectedIndex = personalities.indexOf(persona.personality).coerceAtLeast(0),
                onSelect = { idx -> update(settings.copy(persona = persona.copy(personality = personalities[idx]))) }
            )
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("你希望它怎么称呼你") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = occupation,
                    onValueChange = { occupation = it },
                    label = { Text("你的职业 / 兴趣（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("自定义指令（对回复的额外要求）") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressBounce {
                            update(
                                settings.copy(
                                    persona = persona.copy(
                                        nickname = nickname.trim(),
                                        occupation = occupation.trim(),
                                        customInstructions = instructions.trim()
                                    )
                                )
                            )
                            onToast("已保存个性化设置，新对话将应用此偏好")
                        }
                        .background(LocalChatColors.current.textPrimary, androidx.compose.foundation.shape.RoundedCornerShape(50))
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("保存个性设置", color = LocalChatColors.current.background, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        SettingsSectionLabel("记忆")
        SettingsGroupCard {
            SettingSwitchRow(
                title = "参考已保存的记忆",
                subtitle = "允许助手记住你的偏好与称呼",
                checked = persona.enableMemory,
                onCheckedChange = { v -> update(settings.copy(persona = persona.copy(enableMemory = v))) }
            )
            SettingSwitchRow(
                title = "参考历史聊天记录",
                subtitle = "在后续对话中结合此前聊过的上下文",
                checked = persona.referenceHistory,
                onCheckedChange = { v -> update(settings.copy(persona = persona.copy(referenceHistory = v))) },
                showDivider = false
            )
        }

        SettingsSectionLabel("插件与能力（预览）")
        SettingsGroupCard {
            SettingRow(
                title = "本地工具能力",
                subtitle = "已内置：图片附件理解占位、文件解析预览、流式传输插件接口",
                showChevron = false,
                onClick = {}
            )
        }
    }
}

@Composable
private fun GeneralPage(
    settings: AppSettings,
    update: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    DetailScaffold(title = "常规", onBack = onBack) {
        SettingsSectionLabel("外观与显示")
        SettingsGroupCard {
            val modes = listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM)
            SettingChoiceRow(
                title = "主题",
                options = listOf("深色", "浅色", "跟随系统"),
                selectedIndex = modes.indexOf(settings.themeMode).coerceAtLeast(0),
                onSelect = { idx -> update(settings.copy(themeMode = modes[idx])) }
            )
            SettingSliderRow(
                title = "字体大小",
                valueText = "${(settings.fontScale * 100).toInt()}%",
                value = settings.fontScale,
                valueRange = 0.85f..1.2f,
                onValueChange = { update(settings.copy(fontScale = it)) }
            )
            SettingSwitchRow(
                title = "显示思考过程",
                subtitle = "在支持推理的回答中展示思考摘要",
                checked = settings.showReasoning,
                onCheckedChange = { update(settings.copy(showReasoning = it)) }
            )
        }

        SettingsSectionLabel("交互")
        SettingsGroupCard {
            SettingSwitchRow(
                title = "回车键发送消息",
                subtitle = "开启后键盘回车直接发送，关闭则换行",
                checked = settings.enterToSend,
                onCheckedChange = { update(settings.copy(enterToSend = it)) }
            )
            SettingSwitchRow(
                title = "触感反馈",
                checked = settings.hapticFeedback,
                onCheckedChange = { update(settings.copy(hapticFeedback = it)) }
            )
            SettingSwitchRow(
                title = "流式回复自动滚动",
                checked = settings.autoScrollStream,
                onCheckedChange = { update(settings.copy(autoScrollStream = it)) },
                showDivider = false
            )
        }

        SettingsSectionLabel("默认模型")
        SettingsGroupCard {
            BuiltInModels.forEachIndexed { idx, model ->
                SettingRow(
                    title = model.name,
                    subtitle = model.subtitle,
                    showChevron = false,
                    showDivider = idx < BuiltInModels.lastIndex,
                    trailing = {
                        if (settings.selectedModel == model.name) {
                            Icon(Icons.Rounded.Check, contentDescription = "已选择", tint = LocalChatColors.current.accent)
                        }
                    },
                    onClick = { update(settings.copy(selectedModel = model.name)) }
                )
            }
        }
    }
}

@Composable
private fun UsagePage(todayCount: Int, onBack: () -> Unit, onToast: (String) -> Unit) {
    DetailScaffold(title = "用量与限额", onBack = onBack) {
        SettingsSectionLabel("今日用量")
        SettingsGroupCard {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("今日已发送消息", color = LocalChatColors.current.textPrimary, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Text("$todayCount / 60", color = LocalChatColors.current.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { (todayCount / 60f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = LocalChatColors.current.accent,
                    trackColor = LocalChatColors.current.composer
                )
                Spacer(Modifier.height(12.dp))
                Text("已汇总同步设备的发送次数。60 条为演示额度，实际限额由上游决定。", color = LocalChatColors.current.textSecondary, fontSize = 13.sp)
            }
        }
        SettingsSectionLabel("套餐与模型额度（模拟）")
        SettingsGroupCard {
            SettingRow(title = "ChatTPG 5.2", subtitle = "当前套餐 · Plus 预览", showChevron = false, showDivider = true, trailing = { Text("充裕", color = LocalChatColors.current.accent, fontSize = 14.sp) })
            SettingRow(title = "语音对话", subtitle = "高级语音模拟额度", showChevron = false, showDivider = false, trailing = { Text("可用", color = LocalChatColors.current.textSecondary, fontSize = 14.sp) })
        }
    }
}

@Composable
private fun NotificationsPage(settings: AppSettings, update: (AppSettings) -> Unit, onBack: () -> Unit) {
    DetailScaffold(title = "通知", onBack = onBack) {
        SettingsGroupCard {
            SettingSwitchRow(title = "接收通知", subtitle = "回复完成或后台任务结束时提醒", checked = settings.notificationsEnabled, onCheckedChange = { update(settings.copy(notificationsEnabled = it)) })
            SettingSwitchRow(title = "提示音", checked = settings.soundEnabled, onCheckedChange = { update(settings.copy(soundEnabled = it)) })
            SettingSwitchRow(title = "震动", checked = settings.vibrateEnabled, onCheckedChange = { update(settings.copy(vibrateEnabled = it)) }, showDivider = false)
        }
    }
}

@Composable
private fun VoiceSettingsPage(settings: AppSettings, update: (AppSettings) -> Unit, onBack: () -> Unit, onPreviewVoice: () -> Unit) {
    val voices = listOf("晓晓（温柔自然）", "云希（清朗男声）", "知薇（甜美少女）", "沉稳旁白（纪录片风）")
    DetailScaffold(title = "语音", onBack = onBack) {
        SettingsSectionLabel("朗读音色（本地 TTS 以设备引擎为准）")
        SettingsGroupCard {
            voices.forEachIndexed { idx, name ->
                SettingRow(
                    title = name,
                    showChevron = false,
                    showDivider = idx < voices.lastIndex,
                    trailing = {
                        if (settings.voiceName == name) Icon(Icons.Rounded.Check, contentDescription = null, tint = LocalChatColors.current.accent)
                    },
                    onClick = { update(settings.copy(voiceName = name)) }
                )
            }
        }
        SettingsSectionLabel("语速与语调")
        SettingsGroupCard {
            SettingSliderRow(
                title = "语速",
                valueText = String.format(java.util.Locale.CHINESE, "%.2fx", settings.voiceSpeed),
                value = settings.voiceSpeed,
                valueRange = 0.6f..1.8f,
                onValueChange = { update(settings.copy(voiceSpeed = it)) }
            )
            SettingSliderRow(
                title = "音调",
                valueText = String.format(java.util.Locale.CHINESE, "%.2f", settings.voicePitch),
                value = settings.voicePitch,
                valueRange = 0.6f..1.6f,
                onValueChange = { update(settings.copy(voicePitch = it)) }
            )
            SettingSwitchRow(title = "自动朗读回复", checked = settings.autoSpeakReplies, onCheckedChange = { update(settings.copy(autoSpeakReplies = it)) }, showDivider = false)
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onPreviewVoice) {
            Text("▶ 试听当前语音设置", color = LocalChatColors.current.accent, fontSize = 16.sp)
        }
    }
}
