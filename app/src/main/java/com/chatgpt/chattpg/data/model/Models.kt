package com.chatgpt.chattpg.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class MessageRole { USER, ASSISTANT }

@Serializable
enum class AttachmentKind { IMAGE, FILE }

@Serializable
@Immutable
data class Attachment(
    val id: String,
    val kind: AttachmentKind,
    val uri: String,
    val name: String,
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val caption: String = ""
)

@Serializable
enum class MessageStatus { SENDING, THINKING, STREAMING, DONE, STOPPED, ERROR }

@Serializable
@Immutable
data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val attachments: List<Attachment> = emptyList(),
    val status: MessageStatus = MessageStatus.DONE,
    val feedback: Int = 0,
    val reasoning: String = "",
    val errorMessage: String? = null,
    val modelLabel: String = ""
)

@Serializable
@Immutable
data class Conversation(
    val id: String,
    val title: String,
    val messages: List<ChatMessage> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
    val archived: Boolean = false
)

@Serializable
enum class ThemeMode { DARK, LIGHT, SYSTEM }

enum class TransportType { SERVER, MOCK }

data class TransportConfig(
    val simulateLatencyMs: Long = 26L,
    val simulateThinkingMs: Long = 900L
)

@Serializable
@Immutable
data class PersonaConfig(
    val nickname: String = "",
    val occupation: String = "",
    val personality: String = "default",
    val customInstructions: String = "",
    val enableMemory: Boolean = true,
    val referenceHistory: Boolean = true
)

@Serializable
@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val fontScale: Float = 1.0f,
    val enterToSend: Boolean = false,
    val hapticFeedback: Boolean = true,
    val autoScrollStream: Boolean = true,
    val showReasoning: Boolean = true,
    val selectedModel: String = "ChatTPG 5.2",
    val notificationsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val voiceName: String = "晓晓（温柔自然）",
    val voiceSpeed: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val autoSpeakReplies: Boolean = false,
    val wellBeingReminder: Boolean = false,
    val trainingOptOut: Boolean = true,
    val improveModel: Boolean = false,
    val persona: PersonaConfig = PersonaConfig()
)

data class ModelOption(
    val id: String,
    val name: String,
    val subtitle: String,
    val badge: String = ""
)

val BuiltInModels = listOf(
    ModelOption("gpt-5.2", "ChatTPG 5.2", "适合日常问答与复杂任务的旗舰模型", "默认"),
    ModelOption("gpt-5.2-thinking", "ChatTPG 5.2 思考", "更深入的多步推理，回答前充分思考", "深度思考"),
    ModelOption("gpt-5-mini", "ChatTPG 5 mini", "轻量快速，即时响应", "极速")
)
