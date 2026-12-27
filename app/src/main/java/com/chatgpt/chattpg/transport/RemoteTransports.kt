package com.chatgpt.chattpg.transport

import com.chatgpt.chattpg.BuildConfig
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.AttachmentKind
import com.chatgpt.chattpg.data.model.MessageRole
import com.chatgpt.chattpg.data.model.TransportConfig
import com.chatgpt.chattpg.data.model.TransportType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import kotlinx.serialization.json.*
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object ServerApi {
    val http = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS).writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(false).build()
    val json = "application/json; charset=utf-8".toMediaType()

    fun request(path: String) = Request.Builder().url("${BuildConfig.SERVER_URL}/api/$path")
        .header("X-ChatTPG", "1").apply {
            if (BuildConfig.CLIENT_TOKEN.isNotBlank()) header("Authorization", "Bearer ${BuildConfig.CLIENT_TOKEN}")
        }

    fun Response.requireSuccess() {
        if (!isSuccessful) throw IOException("HTTP $code")
    }
}

/** All upstream selection and credentials stay on the server. */
class ServerTransport(private val fetchBlob: (suspend (String) -> File?)? = null) : ChatTransport {
    override val type = TransportType.SERVER
    private val client = ServerApi.http.newBuilder().readTimeout(320, TimeUnit.SECONDS).build()

    override fun streamCompletion(request: CompletionRequest): Flow<StreamEvent> = callbackFlow {
        val body = buildJsonObject {
            put("conversation_id", request.conversationId)
            put("message_id", request.messageId)
            put("prompt", request.prompt)
            put("model", request.model)
            put("system_instruction", request.systemInstruction)
            put("enable_memory", request.enableMemory)
            put("reference_history", request.referenceHistory)
            putJsonArray("history") {
                request.history.takeLast(20).forEach { msg -> addJsonObject {
                    put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
                    put("content", msg.content)
                } }
            }
            putJsonArray("attachments") {
                request.attachments.forEach { a -> addJsonObject {
                    put("name", a.name)
                    put("mimeType", a.mimeType)
                    put("uri", a.uri)
                } }
            }
        }
        val call = client.newCall(ServerApi.request("chat").post(body.toString().toRequestBody(ServerApi.json)).build())
        // The reader runs in the producer scope so it can suspend for attachment downloads.
        // Cancelling the collector cancels it too; awaitClose then aborts the socket.
        launch {
            try {
                call.execute().use { response ->
                    with(ServerApi) { response.requireSuccess() }
                    val source = response.body?.source() ?: throw IOException("服务端没有返回内容")
                    while (true) {
                        ensureActive()
                        val line = source.readUtf8Line() ?: throw IOException("服务端回复中断")
                        val event = Json.parseToJsonElement(line).jsonObject
                        event["error"]?.let { throw IOException(it.jsonPrimitive.content) }
                        if (event["done"]?.jsonPrimitive?.booleanOrNull == true) break
                        // Keepalive lines carry none of these fields.
                        val produced = when {
                            event.containsKey("delta") -> StreamEvent.TextDelta(event.getValue("delta").jsonPrimitive.content)
                            event["status"]?.jsonPrimitive?.contentOrNull == "image" -> StreamEvent.Pending("正在生成图片")
                            event.containsKey("attachment") -> event.getValue("attachment").jsonObject
                                .let { produce(it) }?.let { StreamEvent.AttachmentProduced(it) }
                            else -> null
                        }
                        if (produced != null && trySendBlocking(produced).isFailure) return@use
                    }
                    trySendBlocking(StreamEvent.Completed())
                    close()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { close(e) }
        }
        awaitClose { call.cancel() }
    }.flowOn(Dispatchers.IO)

    /** A produced image is cached locally; when that fails the sync layer fetches it later. */
    private suspend fun produce(a: JsonObject): Attachment? {
        val uri = a["uri"]?.jsonPrimitive?.contentOrNull ?: return null
        fun text(key: String) = a[key]?.jsonPrimitive?.contentOrNull
        val attachment = Attachment(
            id = text("id") ?: uri,
            kind = AttachmentKind.IMAGE,
            uri = uri,
            name = text("name") ?: "图片",
            mimeType = text("mimeType") ?: "",
            sizeBytes = a["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L
        )
        if (!uri.startsWith("blob:")) return attachment
        val file = runCatching { fetchBlob?.invoke(uri.removePrefix("blob:")) }.getOrNull() ?: return attachment
        return attachment.copy(uri = file.toURI().toASCIIString(), sizeBytes = file.length())
    }

    override suspend fun checkStatus(config: TransportConfig) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(ServerApi.request("state?since=-1").build()).execute().use {
                TransportStatus(it.isSuccessful, "ChatTPG", "HTTP ${it.code}")
            }
        }.getOrElse { TransportStatus(false, "服务端不可达", "请检查网络") }
    }
}
