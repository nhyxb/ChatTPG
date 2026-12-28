package com.chatgpt.chattpg.ui.chat

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chatgpt.chattpg.data.ConversationStore
import com.chatgpt.chattpg.data.SampleMedia
import com.chatgpt.chattpg.data.SettingsStore
import com.chatgpt.chattpg.data.model.AppSettings
import com.chatgpt.chattpg.data.model.BuiltInModels
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.AttachmentKind
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.data.model.Conversation
import com.chatgpt.chattpg.data.model.MessageRole
import com.chatgpt.chattpg.data.model.MessageStatus
import com.chatgpt.chattpg.data.model.ThemeMode
import com.chatgpt.chattpg.data.ServerSync
import com.chatgpt.chattpg.data.SyncState
import com.chatgpt.chattpg.data.mergeState
import com.chatgpt.chattpg.transport.CompletionRequest
import com.chatgpt.chattpg.transport.StreamEvent
import com.chatgpt.chattpg.transport.ReplyLookup
import kotlinx.coroutines.CoroutineStart
import com.chatgpt.chattpg.transport.ChatTransport
import com.chatgpt.chattpg.transport.MockChatTransport
import com.chatgpt.chattpg.transport.ServerTransport
import com.chatgpt.chattpg.transport.TransportStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ChatUiState(
    val isReady: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val activeConversationId: String? = null,
    val settings: AppSettings = AppSettings(),
    val composerText: String = "",
    val pendingAttachments: List<Attachment> = emptyList(),
    val uploads: Map<String, Int> = emptyMap(),
    val importingCount: Int = 0,
    val usageCountToday: Int = 0,
    val transportTesting: Boolean = false,
    val transportStatus: TransportStatus? = null,
    /** 正在等待后台结果（如图片生成）的助手消息 ID，仅存在于内存。 */
    val pendingImages: Set<String> = emptySet()
) {
    val activeConversation: Conversation?
        get() = activeConversationId?.let { id -> conversations.firstOrNull { it.id == id } }

    val activeMessages: List<ChatMessage>
        get() = activeConversation?.messages.orEmpty()

    val activeStreamingMessage: ChatMessage?
        get() = activeConversation?.messages?.lastOrNull {
            it.role == MessageRole.ASSISTANT && (it.status == MessageStatus.THINKING || it.status == MessageStatus.STREAMING)
        }

    val isGeneratingInActive: Boolean get() = activeStreamingMessage != null

    val sortedConversations: List<Conversation>
        get() = conversations
            .filter { !it.archived }
            .sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt })
}

// Sync may reorder conversations or remove the streamed message. Treat its index as a hint.
internal inline fun ChatUiState.editMessage(
    conversationId: String,
    messageId: String,
    indexHint: Int = -1,
    updatedAt: Long? = null,
    transform: (ChatMessage) -> ChatMessage
): ChatUiState {
    val chatIndex = conversations.indexOfFirst { it.id == conversationId }
    if (chatIndex < 0) return this
    val chat = conversations[chatIndex]
    val index = if (chat.messages.getOrNull(indexHint)?.id == messageId) {
        indexHint
    } else chat.messages.indexOfLast { it.id == messageId }
    if (index < 0) return this
    val messages = chat.messages.toMutableList()
    messages[index] = transform(messages[index])
    val result = conversations.toMutableList()
    result[chatIndex] = chat.copy(messages = messages, updatedAt = updatedAt ?: chat.updatedAt)
    return copy(conversations = result)
}

internal val ChatMessage.awaitingReply: Boolean
    get() = role == MessageRole.ASSISTANT && (status == MessageStatus.THINKING || status == MessageStatus.STREAMING)

internal fun ChatMessage.recovered(result: ReplyLookup.Ready): ChatMessage =
    if (!awaitingReply) this else copy(
        content = result.content, attachments = result.attachments, errorMessage = result.error,
        status = if (result.error == null) MessageStatus.DONE else MessageStatus.ERROR
    )

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val conversationStore = ConversationStore(application)
    private val server: ChatTransport by lazy { ServerTransport(sync::fetchBlob) }
    private val sync = ServerSync(application.filesDir)
    private val syncRequests = Channel<Unit>(Channel.CONFLATED)
    private var syncedUsage = emptyMap<String,Int>()

    private val _uiState = MutableStateFlow(ChatUiState(settings = settingsStore.load(), usageCountToday = settingsStore.todayUsageCount()))
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = Channel<String>(Channel.BUFFERED)
    val snackbarEvents = _snackbarEvents.receiveAsFlow()

    /** key = "${conversationId}:${messageId}" */
    private val streamJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()

    private val recoveryRequests = Channel<Unit>(Channel.CONFLATED)

    fun onForeground() {
        if (!_uiState.value.isReady) return
        syncRequests.trySend(Unit)
        recoveryRequests.trySend(Unit)
    }

    // A socket can still look live after Android resumes. Check the same IDs even
    // then, and replace partial content atomically if the server finished first.
    private suspend fun recoverReplies() {
        for (chat in _uiState.value.conversations) {
            for (message in chat.messages.filter { it.awaitingReply }) {
                val key = "${chat.id}:${message.id}"
                val live = streamJobs[key]
                val result = try {
                    server.lookup(chat.id, message.id)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { continue }
                val current = _uiState.value.conversations.find { it.id == chat.id }
                    ?.messages?.find { it.id == message.id }
                if (current?.awaitingReply != true) continue
                val ready = when (result) {
                    ReplyLookup.Pending -> continue
                    ReplyLookup.Missing -> {
                        if (live != null) continue
                        ReplyLookup.Ready(message.content, message.attachments, "回复中断，服务端没有可恢复的结果，请重试")
                    }
                    is ReplyLookup.Ready -> result
                }
                _uiState.update { state ->
                    state.editMessage(chat.id, message.id, updatedAt = System.currentTimeMillis()) { it.recovered(ready) }
                }
                live?.cancel()
                clearPendingImage(message.id)
                persistNow()
            }
        }
    }

    private val uploadJobs = mutableMapOf<String, Job>()

    fun retryUpload(a: Attachment) {
        uploadJobs.remove(a.id)?.cancel()
        uploadJobs[a.id] = viewModelScope.launch {
            val job = coroutineContext[Job]!!
            fun status(value: Int) {
                _uiState.update { state ->
                    if (job.isActive && state.pendingAttachments.any { it.id == a.id })
                        state.copy(uploads = state.uploads + (a.id to value)) else state
                }
            }
            status(0)
            try {
                sync.preUpload(a, ::status)
                status(100)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                status(-1)
                _snackbarEvents.send(if (a.sizeBytes > 64L * 1024 * 1024) "单个附件不能超过 64 MiB" else "上传失败，点击附件下方重试")
            }
        }
    }

    init {
        viewModelScope.launch {
            uiState.map { it.pendingAttachments }.distinctUntilChanged().collect { pending ->
                val ids = pending.map { it.id }.toSet()
                (uploadJobs.keys - ids).forEach { uploadJobs.remove(it)?.cancel() }
                _uiState.update { state -> state.copy(uploads = state.uploads.filterKeys { it in ids }) }
                pending.filterNot { it.id in uploadJobs }.forEach(::retryUpload)
            }
        }
        viewModelScope.launch {
            val list = try { conversationStore.load() } catch (e: Exception) {
                _snackbarEvents.send("本机会话文件无法读取，已暂停同步以保护历史记录")
                return@launch
            }
            val interrupted = list.filter { c -> c.messages.any { it.awaitingReply } }.maxByOrNull { it.updatedAt }
            _uiState.update { it.copy(conversations = list, isReady = true, activeConversationId = interrupted?.id) }
            launch {
                while (isActive) {
                    recoveryRequests.receive()
                    while (_uiState.value.conversations.any { c -> c.messages.any { it.awaitingReply } }) {
                        recoverReplies()
                        withTimeoutOrNull(3000L) { recoveryRequests.receive() }
                    }
                }
            }
            if (interrupted != null) recoveryRequests.trySend(Unit)
            while (isActive) {
                val status = try {
                    synchronize()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val reason = when (e.message) {
                        "HTTP 401" -> "客户端令牌无效，请检查编译配置"
                        "HTTP 409" -> "其他设备刚刚更新，正在重新合并"
                        "HTTP 413" -> "同步数据超过服务端限制"
                        else -> "已保留本机数据，稍后自动重试"
                    }
                    TransportStatus(false, "待同步", reason)
                }
                _uiState.update { it.copy(transportTesting = false, transportStatus = status) }
                withTimeoutOrNull(if (status.connected) 10000L else 5000L) { syncRequests.receive() }
            }
        }
    }

    private suspend fun synchronize(): TransportStatus {
        val start = _uiState.value
        val key = "${settingsStore.today()}:${settingsStore.deviceId}"
        // 主题是每台设备的本地偏好：同步载荷中固定用 DARK 占位，回传时始终保留本机当前主题，
        // 避免手机与网页端互相覆盖主题。
        val snapshot = SyncState(conversations = start.conversations.map { c ->
            c.copy(messages = c.messages.filter { it.status != MessageStatus.STREAMING && it.status != MessageStatus.THINKING })
        }, settings = start.settings.copy(themeMode = ThemeMode.DARK), usage = mapOf(key to settingsStore.todayUsageCount()))
        val result = sync.exchange(snapshot)
        syncedUsage = result.local.usage
        // Rebase changes made while the network was busy, including live reply placeholders.
        _uiState.update { current ->
            val localTheme = current.settings.themeMode
            val merged = mergeState(snapshot, snapshot.copy(conversations = current.conversations, settings = current.settings), result.local)
            val mergedSettings = (merged.settings ?: current.settings).copy(themeMode = localTheme)
            current.copy(conversations = merged.conversations, settings = mergedSettings,
                activeConversationId = current.activeConversationId?.takeIf { id -> merged.conversations.any { it.id == id } },
                usageCountToday = totalUsage())
        }
        val applied = _uiState.value
        if (applied.settings != start.settings) settingsStore.save(applied.settings)
        if (applied.conversations != start.conversations) conversationStore.save(applied.conversations)
        sync.acknowledge(result.wire)
        return if (result.missing) TransportStatus(false, "部分附件未同步", "文件已丢失或单个文件超过 64 MiB，其他数据已同步")
            else TransportStatus(true, "已同步", "服务端版本 ${result.wire.revision}，每 10 秒检查更新")
    }

    private fun totalUsage(): Int {
        val today = settingsStore.today()
        return settingsStore.todayUsageCount() + syncedUsage.filterKeys {
            it.startsWith("$today:") && it != "$today:${settingsStore.deviceId}"
        }.values.sum()
    }

    override fun onCleared() {
        super.onCleared()
        streamJobs.values.forEach { it.cancel() }
        streamJobs.clear()
    }

    fun setComposerText(text: String) {
        _uiState.update { it.copy(composerText = text) }
    }

    fun updateSettings(newSettings: AppSettings) {
        val previous = _uiState.value.settings
        settingsStore.save(newSettings)
        _uiState.update { it.copy(settings = newSettings) }
        // 只改主题时仅保存在本机，不触发服务端同步。
        if (newSettings.copy(themeMode = ThemeMode.DARK) != previous.copy(themeMode = ThemeMode.DARK)) {
            syncRequests.trySend(Unit)
        }
    }

    fun selectConversation(id: String?) {
        _uiState.update { it.copy(activeConversationId = id, pendingAttachments = emptyList()) }
    }

    fun newChat() {
        _uiState.update { it.copy(activeConversationId = null, composerText = "", pendingAttachments = emptyList()) }
    }

    private fun deriveTitle(prompt: String, attachments: List<Attachment>): String {
        if (prompt.isNotBlank()) {
            val firstLine = prompt.lineSequence().firstOrNull().orEmpty().trim()
            return if (firstLine.length > 18) firstLine.take(18) + "…" else firstLine
        }
        return if (attachments.any { it.kind == AttachmentKind.IMAGE }) "图片讨论" else "附件对话"
    }

    fun sendCurrent(overrideText: String? = null, overrideAttachments: List<Attachment>? = null) {
        val state = _uiState.value
        val prompt = (overrideText ?: state.composerText).trim()
        val attachments = overrideAttachments ?: state.pendingAttachments
        if (overrideAttachments == null && (state.importingCount > 0 || attachments.any { state.uploads[it.id] != 100 })) return
        if (prompt.isEmpty() && attachments.isEmpty()) return

        // 如果当前会话正在流式输出，先停止当前回复再发送（与 ChatTPG 行为一致）
        state.activeStreamingMessage?.let { stopGenerating(state.activeConversationId) }

        val convId = state.activeConversationId ?: UUID.randomUUID().toString()
        val userMsgId = UUID.randomUUID().toString()
        val assistantMsgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val userMsg = ChatMessage(
            id = userMsgId,
            role = MessageRole.USER,
            content = prompt,
            attachments = attachments,
            status = MessageStatus.DONE,
            createdAt = now
        )
        val assistantMsg = ChatMessage(
            id = assistantMsgId,
            role = MessageRole.ASSISTANT,
            content = "",
            status = MessageStatus.THINKING,
            createdAt = now + 1,
            modelLabel = state.settings.selectedModel
        )

        if (overrideText == null) {
            _uiState.update { it.copy(composerText = "", pendingAttachments = emptyList()) }
        }

        _uiState.update { current ->
            val list = current.conversations.toMutableList()
            val idx = list.indexOfFirst { it.id == convId }
            if (idx >= 0) {
                list[idx] = list[idx].copy(
                    messages = list[idx].messages + userMsg + assistantMsg,
                    updatedAt = now,
                    archived = false
                )
            } else {
                list.add(
                    0,
                    Conversation(
                        id = convId,
                        title = deriveTitle(prompt, attachments),
                        messages = listOf(userMsg, assistantMsg),
                        updatedAt = now
                    )
                )
            }
            current.copy(conversations = list, activeConversationId = convId)
        }

        settingsStore.incrementUsage()
        _uiState.update { it.copy(usageCountToday = totalUsage()) }
        launchAssistantStream(convId, assistantMsgId)
    }

    fun stopGenerating(conversationId: String? = _uiState.value.activeConversationId) {
        val convId = conversationId ?: return
        val activeMsg = _uiState.value.conversations.firstOrNull { it.id == convId }?.messages
            ?.lastOrNull { it.status == MessageStatus.THINKING || it.status == MessageStatus.STREAMING } ?: return
        val key = "$convId:${activeMsg.id}"
        streamJobs.remove(key)?.cancel()
        cancelRemote(convId, activeMsg.id)
        _uiState.update { state ->
            state.copy(
                pendingImages = state.pendingImages - activeMsg.id,
                conversations = state.conversations.map { conv ->
                    if (conv.id != convId) conv else conv.copy(
                        messages = conv.messages.map { msg ->
                            if (msg.id == activeMsg.id) {
                                if (msg.content.isBlank() && msg.attachments.isEmpty()) msg.copy(status = MessageStatus.STOPPED, content = "*已停止生成*")
                                else msg.copy(status = MessageStatus.STOPPED)
                            } else msg
                        }
                    )
                }
            )
        }
        viewModelScope.launch {
            persistNow()
        }
    }

    private val cancelling = java.util.concurrent.ConcurrentHashMap<String, Job>()

    private fun cancelRemote(convId: String, messageId: String) {
        val job = viewModelScope.launch {
            try { server.cancel(convId, messageId) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Local stop remains final even while offline. */ }
        }
        cancelling[convId] = job
        job.invokeOnCompletion { cancelling.remove(convId, job) }
    }

    private fun launchAssistantStream(convId: String, assistantMsgId: String, mock: Boolean = false) {
        val jobKey = "$convId:$assistantMsgId"
        streamJobs.remove(jobKey)?.cancel()

        val job = viewModelScope.launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
            val conv = _uiState.value.conversations.firstOrNull { it.id == convId }
            val assistantIndex = conv?.messages?.indexOfFirst { it.id == assistantMsgId } ?: -1
            if (conv == null || assistantIndex <= 0) return@launch
            val assistantMsg = conv.messages[assistantIndex]
            val userMsg = conv.messages[assistantIndex - 1]
            val priorHistory = conv.messages.subList(0, assistantIndex - 1)

            val settings = _uiState.value.settings
            val systemInstruction = buildString {
                if (settings.persona.nickname.isNotBlank()) append("昵称：${settings.persona.nickname}\n")
                if (settings.persona.occupation.isNotBlank()) append("职业：${settings.persona.occupation}\n")
                when (settings.persona.personality) {
                    "witty" -> append("风格：幽默风趣\n")
                    "concise" -> append("风格：简洁干练\n")
                    "empathetic" -> append("风格：温暖共情\n")
                }
                if (settings.persona.customInstructions.isNotBlank()) append("自定义指令：${settings.persona.customInstructions}\n")
            }

            val request = CompletionRequest(
                conversationId = convId,
                messageId = assistantMsgId,
                model = BuiltInModels.firstOrNull { it.name == settings.selectedModel }?.id ?: settings.selectedModel,
                prompt = userMsg.content,
                history = if (settings.persona.referenceHistory) priorHistory else emptyList(),
                enableMemory = settings.persona.enableMemory,
                referenceHistory = settings.persona.referenceHistory,
                attachments = userMsg.attachments,
                systemInstruction = systemInstruction
            )

            val textBuilder = StringBuilder(assistantMsg.content)
            val reasoningBuilder = StringBuilder(assistantMsg.reasoning)
            val producedAttachments = assistantMsg.attachments.toMutableList()
            var dirty = false
            var waitingForText = assistantMsg.status == MessageStatus.THINKING
            var lastFlush = System.nanoTime()

            fun flush(force: Boolean = false) {
                if (!dirty) return
                val now = System.nanoTime()
                if (!force && now - lastFlush < 36_000_000L) return
                lastFlush = now
                dirty = false
                val snapshotText = textBuilder.toString()
                val snapshotReason = reasoningBuilder.toString()
                val snapshotAtt = producedAttachments.toList()
                _uiState.update { state ->
                    state.editMessage(convId, assistantMsgId, indexHint = assistantIndex) {
                        if (!it.awaitingReply) it else it.copy(content = snapshotText, reasoning = snapshotReason, attachments = snapshotAtt)
                    }
                }
            }

            fun updateReply(transform: (ChatMessage) -> ChatMessage) {
                updateMessage(convId, assistantMsgId) { if (it.awaitingReply) transform(it) else it }
            }

            var submitted = false
            try {
                // Persist the request ID before the server can accept the turn.
                persistNow()
                cancelling[convId]?.join()
                val transport = if (mock) MockChatTransport() else server
                val payload = if (mock) request else request.copy(attachments = sync.prepare(request.attachments))
                submitted = !mock
                transport.streamCompletion(payload).collect { event ->
                    when (event) {
                        is StreamEvent.Thinking -> {
                            waitingForText = true
                            updateReply { it.copy(status = MessageStatus.THINKING) }
                        }
                        is StreamEvent.ReasoningDelta -> {
                            if (settings.showReasoning) {
                                reasoningBuilder.append(event.delta)
                                dirty = true
                                flush()
                            }
                        }
                        is StreamEvent.TextDelta -> {
                            if (waitingForText) {
                                waitingForText = false
                                flush(force = true)
                                updateReply { it.copy(status = MessageStatus.STREAMING) }
                            }
                            textBuilder.append(event.delta)
                            dirty = true
                            flush(force = false)
                        }
                        is StreamEvent.Pending -> {
                            if (waitingForText) {
                                waitingForText = false
                                updateReply { it.copy(status = MessageStatus.STREAMING) }
                            }
                            _uiState.update { state ->
                                if (assistantMsgId in state.pendingImages) state
                                else state.copy(pendingImages = state.pendingImages + assistantMsgId)
                            }
                        }
                        is StreamEvent.AttachmentProduced -> {
                            producedAttachments.add(event.attachment)
                            dirty = true
                            flush(force = true)
                            clearPendingImage(convId, assistantMsgId)
                        }
                        is StreamEvent.Completed -> {
                            flush(force = true)
                            updateReply { it.copy(status = MessageStatus.DONE) }
                        }
                        is StreamEvent.Failed -> {
                            flush(force = true)
                            updateReply {
                                it.copy(
                                    status = MessageStatus.ERROR,
                                    errorMessage = event.message,
                                    content = it.content
                                )
                            }
                        }
                    }
                }
                flush(force = true)
                // 流结束后兜底：若没有任何事件到达（例如空流）；只带图片的回复不补占位文字
                updateReply {
                    if (it.status == MessageStatus.THINKING || it.status == MessageStatus.STREAMING) {
                        if (it.content.isBlank() && it.attachments.isEmpty() && it.status != MessageStatus.ERROR) it.copy(status = MessageStatus.DONE, content = it.content.ifBlank { "（本次回复为空）" })
                        else it.copy(status = MessageStatus.DONE)
                    } else it
                }
                clearPendingImage(convId, assistantMsgId)
                persistNow()
            } catch (ce: CancellationException) {
                // 用户主动停止由 stopGenerating 处理状态；协程取消时不重复写入
                throw ce
            } catch (e: Exception) {
                flush(force = true)
                if (submitted) {
                    streamJobs.remove(jobKey)
                    recoveryRequests.trySend(Unit)
                    return@launch
                }
                updateReply {
                    it.copy(status = MessageStatus.ERROR, errorMessage = e.message ?: "网络请求失败")
                }
                clearPendingImage(convId, assistantMsgId)
                persistNow()
            }
        }
        streamJobs[jobKey] = job
        job.invokeOnCompletion { streamJobs.remove(jobKey, job) }
        job.start()
    }

    private fun clearPendingImage(vararg messageIds: String) {
        _uiState.update { state ->
            if (messageIds.any { it in state.pendingImages }) state.copy(pendingImages = state.pendingImages - messageIds.toSet()) else state
        }
    }

    private suspend fun persistNow() {
        conversationStore.save(_uiState.value.conversations)
        syncRequests.trySend(Unit)
    }

    private fun persistAsync() {
        viewModelScope.launch { persistNow() }
    }

    private fun updateMessage(convId: String, messageId: String, transform: (ChatMessage) -> ChatMessage) {
        _uiState.update { state ->
            state.editMessage(convId, messageId, updatedAt = System.currentTimeMillis(), transform = transform)
        }
    }

    fun regenerate(messageId: String, mock: Boolean = false) {
        val conv = _uiState.value.activeConversation ?: return
        stopGenerating(conv.id)
        val idx = conv.messages.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val target = conv.messages[idx]
        val userIdx = if (target.role == MessageRole.USER) idx else {
            (idx downTo 0).firstOrNull { conv.messages[it].role == MessageRole.USER } ?: return
        }
        val assistantMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.ASSISTANT,
            content = "",
            status = MessageStatus.THINKING,
            modelLabel = _uiState.value.settings.selectedModel
        )
        val kept = conv.messages.subList(0, userIdx + 1)
        _uiState.update { state ->
            state.copy(
                conversations = state.conversations.map { c ->
                    if (c.id != conv.id) c else c.copy(messages = kept + assistantMsg, updatedAt = System.currentTimeMillis())
                }
            )
        }
        launchAssistantStream(conv.id, assistantMsg.id, mock)
    }

    fun editAndResend(userMessageId: String, newText: String) {
        val conv = _uiState.value.activeConversation ?: return
        if (newText.isBlank()) return
        stopGenerating(conv.id)
        val idx = conv.messages.indexOfFirst { it.id == userMessageId && it.role == MessageRole.USER }
        if (idx < 0) return
        val assistantMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.ASSISTANT,
            content = "",
            status = MessageStatus.THINKING,
            modelLabel = _uiState.value.settings.selectedModel
        )
        val editedUser = conv.messages[idx].copy(content = newText.trim())
        val kept = conv.messages.subList(0, idx) + editedUser
        _uiState.update { state ->
            state.copy(
                conversations = state.conversations.map { c ->
                    if (c.id != conv.id) c else c.copy(messages = kept + assistantMsg, updatedAt = System.currentTimeMillis())
                }
            )
        }
        launchAssistantStream(conv.id, assistantMsg.id)
    }

    fun deleteMessage(messageId: String) {
        val convId = _uiState.value.activeConversationId ?: return
        if (_uiState.value.activeStreamingMessage?.id == messageId) stopGenerating(convId)
        _uiState.update { state ->
            state.copy(
                conversations = state.conversations.map { c ->
                    if (c.id != convId) c else c.copy(messages = c.messages.filterNot { it.id == messageId })
                }
            )
        }
        persistAsync()
    }

    fun setFeedback(messageId: String, value: Int) {
        val convId = _uiState.value.activeConversationId ?: return
        updateMessage(convId, messageId) { msg ->
            msg.copy(feedback = if (msg.feedback == value) 0 else value)
        }
        persistAsync()
    }

    fun renameConversation(id: String, newTitle: String) {
        if (newTitle.isBlank()) return
        _uiState.update { state ->
            state.copy(conversations = state.conversations.map { if (it.id == id) it.copy(title = newTitle.trim()) else it })
        }
        persistAsync()
    }

    fun togglePinConversation(id: String) {
        _uiState.update { state ->
            state.copy(conversations = state.conversations.map { if (it.id == id) it.copy(pinned = !it.pinned) else it })
        }
        persistAsync()
    }

    fun deleteConversation(id: String) {
        val removed = _uiState.value.conversations.firstOrNull { it.id == id } ?: return
        stopGenerating(id)
        _uiState.update { state ->
            state.copy(
                conversations = state.conversations.filterNot { it.id == id },
                activeConversationId = if (state.activeConversationId == id) null else state.activeConversationId
            )
        }
        persistAsync()
        viewModelScope.launch {
            _snackbarEvents.send("已删除「${removed.title.take(10)}」")
        }
    }

    fun clearAllHistory() {
        _uiState.value.conversations.forEach { chat ->
            chat.messages.filter { it.awaitingReply }.forEach { cancelRemote(chat.id, it.id) }
        }
        streamJobs.values.forEach { it.cancel() }
        _uiState.update { it.copy(conversations = emptyList(), activeConversationId = null) }
        viewModelScope.launch {
            persistNow()
            _snackbarEvents.send("历史会话已清空")
        }
    }

    fun restoreSampleConversations() {
        viewModelScope.launch {
            _snackbarEvents.send("正在恢复示例会话…")
            val seeded = conversationStore.samples()
            _uiState.update { state ->
                val titles = state.conversations.map { it.title }.toSet()
                state.copy(conversations = state.conversations + seeded.filterNot { it.title in titles })
            }
            persistNow()
            _snackbarEvents.send("已恢复示例历史会话")
        }
    }

    fun importImageUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(importingCount = it.importingCount + uris.size) }
            val imported = mutableListOf<Attachment>()
            for (u in uris) {
                SampleMedia.importUri(context, u, AttachmentKind.IMAGE)?.let { imported.add(it) }
            }
            _uiState.update {
                it.copy(
                    importingCount = (it.importingCount - uris.size).coerceAtLeast(0),
                    pendingAttachments = (it.pendingAttachments + imported).distinctBy { a -> a.uri }
                )
            }
            if (imported.size < uris.size) {
                _snackbarEvents.send("部分图片导入失败，请重试")
            }
        }
    }

    fun importFileUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(importingCount = it.importingCount + uris.size) }
            val imported = mutableListOf<Attachment>()
            for (u in uris) {
                SampleMedia.importUri(context, u, AttachmentKind.FILE)?.let { imported.add(it) }
                    ?: _snackbarEvents.send("文件导入失败，请重新选择")
            }
            _uiState.update {
                it.copy(
                    importingCount = (it.importingCount - uris.size).coerceAtLeast(0),
                    pendingAttachments = (it.pendingAttachments + imported).distinctBy { a -> a.uri }
                )
            }
        }
    }

    fun addSampleImageAttachments() {
        viewModelScope.launch(Dispatchers.IO) {
            val samples = SampleMedia.ensureSampleImages()
            withContext(Dispatchers.Main) {
                _uiState.update { state ->
                    val merged = (state.pendingAttachments + samples).distinctBy { it.uri }
                    state.copy(pendingAttachments = merged)
                }
            }
        }
    }

    fun addSampleFileAttachments() {
        viewModelScope.launch(Dispatchers.IO) {
            val samples = SampleMedia.ensureSampleFiles()
            withContext(Dispatchers.Main) {
                _uiState.update { state ->
                    val merged = (state.pendingAttachments + samples).distinctBy { it.uri }
                    state.copy(pendingAttachments = merged)
                }
            }
        }
    }

    fun addSingleSampleImage(index: Int = 0) {
        viewModelScope.launch(Dispatchers.IO) {
            val samples = SampleMedia.ensureSampleImages()
            val chosen = samples.getOrElse(index) { samples.first() }
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(pendingAttachments = (it.pendingAttachments + chosen).distinctBy { a -> a.uri }) }
            }
        }
    }

    fun addCapturedBitmap(context: Context, bitmap: Bitmap) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(context.filesDir, "attachments/camera_${System.currentTimeMillis()}.png").apply {
                parentFile?.mkdirs()
            }
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            val att = Attachment(
                id = UUID.randomUUID().toString(),
                kind = AttachmentKind.IMAGE,
                uri = Uri.fromFile(file).toString(),
                name = "拍摄照片_${System.currentTimeMillis() % 10000}.jpg",
                mimeType = "image/jpeg",
                sizeBytes = file.length()
            )
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(pendingAttachments = it.pendingAttachments + att) }
            }
        }
    }

    fun removePendingAttachment(id: String) {
        _uiState.update { state -> state.copy(pendingAttachments = state.pendingAttachments.filterNot { it.id == id }) }
    }

    fun syncNow() {
        _uiState.update { it.copy(transportTesting = true) }
        syncRequests.trySend(Unit)
    }

    fun formatConversationForShare(conv: Conversation): String {
        val sb = StringBuilder("# ${conv.title}\n\n")
        conv.messages.forEach { m ->
            if (m.content.isNotBlank()) {
                sb.append(if (m.role == MessageRole.USER) "**我**：" else "**ChatTPG**：").append(m.content).append("\n\n")
            }
        }
        return sb.toString()
    }
}
