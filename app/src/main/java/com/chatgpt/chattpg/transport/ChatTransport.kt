package com.chatgpt.chattpg.transport

import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.data.model.TransportConfig
import com.chatgpt.chattpg.data.model.TransportType
import kotlinx.coroutines.flow.Flow

/**
 * 独立消息传输层协议。
 *
 * UI 与 ViewModel 只依赖 [ChatTransport] 接口和 [StreamEvent] 事件流，不感知底层使用
 * 模拟数据、WebSocket、Webhook、HTTP 长轮询还是 AstrBot API。取消 Flow 收集（或取消协程）
 * 只停止本地接收，主动停止还需调用 cancel。
 */
data class CompletionRequest(
    val conversationId: String,
    val messageId: String,
    val model: String,
    val prompt: String,
    val history: List<ChatMessage>,
    val attachments: List<Attachment> = emptyList(),
    val systemInstruction: String = "",
    val config: TransportConfig = TransportConfig(),
    val enableMemory: Boolean = true,
    val referenceHistory: Boolean = true
)

sealed interface StreamEvent {
    data class Thinking(val hint: String = "正在思考") : StreamEvent
    data class ReasoningDelta(val delta: String) : StreamEvent
    data class TextDelta(val delta: String) : StreamEvent
    /** 后台结果仍在进行（例如图片生成中），回复尚未结束。 */
    data class Pending(val hint: String) : StreamEvent
    data class AttachmentProduced(val attachment: Attachment) : StreamEvent
    data class Completed(val finishReason: String = "stop") : StreamEvent
    data class Failed(val message: String, val retryable: Boolean = true) : StreamEvent
}

data class TransportStatus(
    val connected: Boolean,
    val label: String,
    val detail: String
)

sealed interface ReplyLookup {
    data object Pending : ReplyLookup
    data object Missing : ReplyLookup
    data class Ready(val content: String, val attachments: List<Attachment>, val error: String?) : ReplyLookup
}

interface ChatTransport {
    suspend fun lookup(conversationId: String, messageId: String): ReplyLookup = ReplyLookup.Missing
    val type: TransportType
    fun streamCompletion(request: CompletionRequest): Flow<StreamEvent>
    suspend fun cancel(conversationId: String, messageId: String) = Unit
    suspend fun checkStatus(config: TransportConfig): TransportStatus
}
