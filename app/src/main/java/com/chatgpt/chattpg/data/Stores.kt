package com.chatgpt.chattpg.data

import android.content.Context
import com.chatgpt.chattpg.data.model.AppSettings
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.data.model.Conversation
import com.chatgpt.chattpg.data.model.MessageRole
import com.chatgpt.chattpg.data.model.MessageStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("chattpg_settings", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): AppSettings = runCatching {
        val raw = prefs.getString(KEY_SETTINGS, null)
        if (raw == null) {
            val migrated = prefs.getBoolean(KEY_ENTER_SEND_MIGRATED, false)
            if (!migrated) prefs.edit().putBoolean(KEY_ENTER_SEND_MIGRATED, true).apply()
            return AppSettings(enterToSend = true)
        }
        val settings = json.decodeFromString(AppSettings.serializer(), raw)
        val enterMigrated = prefs.getBoolean(KEY_ENTER_SEND_MIGRATED, false)
        val migrated = settings.copy(
            selectedModel = settings.selectedModel.replace("ChatGPT ", "ChatTPG "),
            enterToSend = if (enterMigrated) settings.enterToSend else true
        )
        if (!enterMigrated) prefs.edit().putBoolean(KEY_ENTER_SEND_MIGRATED, true).apply()
        if (settings != migrated || "\"transport\":" in raw) save(migrated)
        migrated
    }.getOrDefault(AppSettings())

    fun save(settings: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(AppSettings.serializer(), settings)).apply()
    }

    val deviceId = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString("device_id", it).apply()
    }
    fun today() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    fun todayUsageCount(): Int {
        val today = today()
        val savedDate = prefs.getString("usage_date", "")
        return if (savedDate == today) prefs.getInt("usage_count", 0) else 0
    }

    fun incrementUsage() {
        val today = today()
        val next = todayUsageCount() + 1
        prefs.edit().putString("usage_date", today).putInt("usage_count", next).apply()
    }

    companion object {
        private const val KEY_SETTINGS = "app_settings_json"
        private const val KEY_ENTER_SEND_MIGRATED = "enter_to_send_default_v2_migrated"
    }
}

class ConversationStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val mutex = Mutex()
    private val file: java.io.File get() = java.io.File(context.filesDir, "conversations_v1.json")

    suspend fun load(): List<Conversation> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (file.exists()) {
                val loaded = json.decodeFromString(ListSerializer(Conversation.serializer()), file.readText(Charsets.UTF_8))
                // Most launches have a clean cache. Only rewrite if an interrupted reply needs repair.
                // Keep assistant IDs and partial text until the server confirms the outcome.
                fun ChatMessage.isPending() = status == MessageStatus.SENDING ||
                    role != MessageRole.ASSISTANT && (status == MessageStatus.THINKING || status == MessageStatus.STREAMING)
                var changed = false
                val sanitized = loaded.map { conv ->
                    if (conv.messages.none { it.isPending() }) return@map conv
                    changed = true
                    conv.copy(
                        messages = conv.messages.mapNotNull { m ->
                            if (m.isPending()) {
                                if (m.content.isBlank() && m.attachments.isEmpty()) null else m.copy(status = MessageStatus.DONE)
                            } else m
                        }
                    )
                }
                if (changed) writeInternal(sanitized)
                return@withContext sanitized
            }
            emptyList()
        }
    }

    suspend fun save(conversations: List<Conversation>) = mutex.withLock {
        withContext(Dispatchers.IO) {
            writeInternal(conversations)
        }
    }

    private fun writeInternal(conversations: List<Conversation>) {
        val tmp = java.io.File(context.filesDir, "conversations_v1.json.tmp")
        tmp.writeText(json.encodeToString(ListSerializer(Conversation.serializer()), conversations), Charsets.UTF_8)
        check(tmp.renameTo(file))
    }

    suspend fun samples(): List<Conversation> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val hour = 3600_000L
        val art = SampleMedia.generateNightRainCatArt()
        val allSampleArts = SampleMedia.ensureSampleImages()

        fun pair(userText: String, assistantText: String, userAtt: List<com.chatgpt.chattpg.data.model.Attachment> = emptyList(), botAtt: List<com.chatgpt.chattpg.data.model.Attachment> = emptyList()) =
            listOf(
                ChatMessage(UUID.randomUUID().toString(), MessageRole.USER, userText, attachments = userAtt, status = MessageStatus.DONE),
                ChatMessage(UUID.randomUUID().toString(), MessageRole.ASSISTANT, assistantText, attachments = botAtt, status = MessageStatus.DONE, modelLabel = "ChatTPG 5.2")
            )

        val specs = listOf(
            Triple("圣诞礼物", pair("圣诞节送女朋友什么礼物比较有新意？", MockContent.sampleReplyFor("圣诞礼物")), now - 2 * hour),
            Triple("表达惊讶", pair("英语和中文里怎么地道地表达惊讶？", MockContent.sampleReplyFor("表达惊讶")), now - 5 * hour),
            Triple("哈基米自主生图", pair("帮我画一张夜雨里的猫咪，霓虹灯氛围", MockContent.sampleReplyFor("生成夜雨猫咪图片"), botAtt = listOf(art)), now - 8 * hour),
            Triple("New chat", pair("用 Markdown 展示一下你的排版能力", MockContent.sampleReplyFor("Markdown 排版")), now - 11 * hour),
            Triple("ChatGPT适合当妈妈的原因", pair("为什么说 ChatGPT 适合当妈妈？", MockContent.sampleReplyFor("妈妈")), now - 20 * hour),
            Triple("生成图片描述", pair("帮我把日落海岸的画面写成一段图片描述", MockContent.sampleReplyFor("图片描述"), userAtt = listOf(allSampleArts[4])), now - 26 * hour),
            Triple("生成夜雨猫咪图片", pair("生成一张夜雨猫咪图片", MockContent.sampleReplyFor("生成夜雨猫咪图片"), botAtt = listOf(allSampleArts[0])), now - 30 * hour),
            Triple("驱动选择", pair("Jetpack Compose 驱动状态更新有哪些最佳实践？", MockContent.sampleReplyFor("Compose 驱动")), now - 46 * hour),
            Triple("回应问候", pair("你好呀，今天心情不错", MockContent.sampleReplyFor("你好呀，今天心情不错")), now - 52 * hour)
        )
        specs.map { (title, msgs, time) ->
            Conversation(
                id = UUID.randomUUID().toString(),
                title = title,
                messages = msgs,
                updatedAt = time
            )
        }
    }
}
