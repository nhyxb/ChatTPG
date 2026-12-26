package com.chatgpt.chattpg.transport

import com.chatgpt.chattpg.data.MockContent
import com.chatgpt.chattpg.data.SampleMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class MockChatTransport : ChatTransport {
    override val type = com.chatgpt.chattpg.data.model.TransportType.MOCK

    override fun streamCompletion(request: CompletionRequest): Flow<StreamEvent> = flow {
        val cfg = request.config
        emit(StreamEvent.Thinking("正在思考"))

        if (request.prompt.contains("Kotlin") || request.prompt.contains("Compose") || request.prompt.contains("代码")) {
            emit(StreamEvent.ReasoningDelta("分析用户关于 Jetpack Compose 的问题，组织 StateFlow 与流式渲染示例……"))
            delay(cfg.simulateThinkingMs.coerceAtMost(600L))
        } else {
            delay(cfg.simulateThinkingMs)
        }

        try {
            val reply = if (request.prompt.isBlank() && request.attachments.isNotEmpty()) {
                buildAttachmentReply(request.attachments)
            } else {
                MockContent.sampleReplyFor(
                    prompt = request.prompt,
                    nickname = request.systemInstruction.takeIf { request.systemInstruction.contains("昵称：") }?.let {
                        it.substringAfter("昵称：").substringBefore("\n")
                    }.orEmpty(),
                    personality = if (request.systemInstruction.contains("幽默")) "witty" else "default"
                )
            }

            val attachments = mutableListOf<com.chatgpt.chattpg.data.model.Attachment>()
            if (request.prompt.isNotBlank() &&
                (request.prompt.contains("图片") || request.prompt.contains("猫") ||
                    request.prompt.contains("生图") || request.prompt.contains("画"))
            ) {
                val art = SampleMedia.generateNightRainCatArt()
                attachments.add(art)
            }

            val step = when {
                cfg.simulateLatencyMs <= 12L -> 8
                cfg.simulateLatencyMs <= 28L -> 5
                cfg.simulateLatencyMs <= 45L -> 3
                else -> 2
            }
            var i = 0
            while (i < reply.length) {
                currentCoroutineContext().ensureActive()
                val end = (i + step).coerceAtMost(reply.length)
                emit(StreamEvent.TextDelta(reply.substring(i, end)))
                i = end
                if (cfg.simulateLatencyMs > 0L) delay(cfg.simulateLatencyMs)
            }

            if (attachments.isNotEmpty()) {
                delay(350L)
                attachments.forEach { emit(StreamEvent.AttachmentProduced(it)) }
            }
            emit(StreamEvent.Completed("stop"))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: MockContent.MockNetworkException) {
            emit(StreamEvent.Failed(e.message ?: "模拟网络异常", retryable = true))
        } catch (e: Exception) {
            emit(StreamEvent.Failed(e.message ?: "未知错误", retryable = true))
        }
    }

    private fun buildAttachmentReply(list: List<com.chatgpt.chattpg.data.model.Attachment>): String {
        val images = list.filter { it.kind == com.chatgpt.chattpg.data.model.AttachmentKind.IMAGE }
        val files = list.filter { it.kind != com.chatgpt.chattpg.data.model.AttachmentKind.IMAGE }
        return buildString {
            append("已收到你发送的 **${list.size} 个附件**")
            if (images.isNotEmpty() && files.isNotEmpty()) append("（${images.size} 张图片、${files.size} 个文件）")
            else if (images.isNotEmpty()) append("（全部为图片）")
            else append("（全部为文件）")
            append("。\n\n### 附件清单\n")
            images.forEach { append("- 🖼 **${it.name}**（${com.chatgpt.chattpg.data.SampleMedia.formatSize(it.sizeBytes)}）— 点击上方缩略图可全屏缩放查看\n") }
            files.forEach { append("- 📄 **${it.name}**（${com.chatgpt.chattpg.data.SampleMedia.formatSize(it.sizeBytes)}）— 点击文件卡可预览内容与文本\n") }
            append("\n> 当前为前端模拟回复：附件已在本机完成导入、缩略图渲染与持久化，后续接入真实多模态接口时可通过 `CompletionRequest.attachments` 直接透传。\n\n")
            append("你可以继续追问，例如「分析这张图的光线色调」或「把这份文档整理成表格」。")
        }
    }

    override suspend fun checkStatus(config: com.chatgpt.chattpg.data.model.TransportConfig): TransportStatus =
        TransportStatus(connected = true, label = "模拟流式引擎运行中", detail = "本地离线数据源 · 无网络请求")
}
