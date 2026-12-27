package com.chatgpt.chattpg.data

import java.net.URI
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.MessageStatus
import com.chatgpt.chattpg.transport.ServerApi
import com.chatgpt.chattpg.transport.ServerApi.requireSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.HashingSink
import okio.blackholeSink
import okio.buffer
import okio.source
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal class ServerSync(directory: File) {
    private val dir = directory.canonicalFile
    private val file = File(dir, "sync_base_v1.json")
    private val downloads = File(dir, "synced_files").apply { mkdirs() }
    private val fileLock = Mutex()
    private val hashes = mutableMapOf<String,String>()
    private var base: SyncState? = null
    private val digest = Regex("[a-f0-9]{64}")

    private fun hash(file: File): String {
        val sink = HashingSink.sha256(blackholeSink())
        sink.buffer().use { out -> file.source().use { out.writeAll(it) } }
        return sink.hash.hex()
    }

    private fun transfer(path: String) = ServerApi.http.newCall(ServerApi.request(path).build()).execute()

    private fun upload(a: Attachment, checkRemote: Boolean): Attachment {
        val src = runCatching { File(URI(a.uri)).canonicalFile }.getOrNull()
        if (src == null || !src.isFile || src.length() > 64L * 1024 * 1024 ||
            src.parentFile?.let { it in listOf(downloads, File(dir,"attachments"), File(dir,"sample_media")) } != true) {
            return a.copy(uri = "missing")
        }
        val key = "${src.path}:${src.length()}:${src.lastModified()}"
        val id = hashes.getOrPut(key) { hash(src) }
        if (checkRemote) {
            val path = "files/$id"
            val exists = ServerApi.http.newCall(ServerApi.request(path).head().build()).execute().use {
                if (it.code == 404) false else { it.requireSuccess(); true }
            }
            if (!exists) ServerApi.http.newCall(ServerApi.request(path).put(src.asRequestBody()).build())
                .execute().use { it.requireSuccess() }
        }
        return a.copy(uri = "blob:$id")
    }

    suspend fun preUpload(attachment: Attachment, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val wire = fileLock.withLock { upload(attachment, false) }
        if (wire.uri == "missing") throw IOException("文件不可用或超过 64 MiB")
        val path = "files/" + wire.uri.removePrefix("blob:")
        val exists = ServerApi.http.newCall(ServerApi.request(path).head().build()).execute().use {
            if (it.code == 404) false else { it.requireSuccess(); true }
        }
        if (!exists) {
            val file = File(URI(attachment.uri))
            val body = object : okhttp3.RequestBody() {
                override fun contentType() = null
                override fun contentLength() = file.length()
                override fun writeTo(sink: okio.BufferedSink) {
                    file.inputStream().use { input ->
                        val buffer = ByteArray(65536)
                        var sent = 0L
                        var last = 0
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            sink.write(buffer, 0, n)
                            sent += n
                            val percent = (sent * 99 / contentLength().coerceAtLeast(1)).toInt()
                            if (percent > last) { progress(percent); last = percent }
                        }
                    }
                }
            }
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                val call = ServerApi.http.newCall(ServerApi.request(path).put(body).build())
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : okhttp3.Callback {
                    override fun onFailure(call: okhttp3.Call, e: IOException) = cont.resumeWith(kotlin.Result.failure(e))
                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                        cont.resumeWith(runCatching { response.use { it.requireSuccess() } })
                    }
                })
            }
        }
    }

    suspend fun prepare(list: List<Attachment>) = withContext(Dispatchers.IO) {
        fileLock.withLock { list.map { a -> upload(a, true).also { if (it.uri == "missing") throw IOException("附件不可用或超过 64 MiB") } } }
    }

    private fun download(a: Attachment): Attachment {
        val id = a.uri.removePrefix("blob:")
        if (id == "missing") return a.copy(uri = "")
        return a.copy(uri = fetch(id).toURI().toASCIIString())
    }

    /** 服务端文件的本地缓存，按 SHA-256 校验；同步与实时回复共用。 */
    suspend fun fetchBlob(id: String): File = withContext(Dispatchers.IO) { fileLock.withLock { fetch(id) } }

    private fun fetch(id: String): File {
        if (!digest.matches(id)) throw IOException("附件编号无效")
        val target = File(downloads, id)
        if (!target.exists()) {
            val tmp = File(downloads, "$id.tmp")
            transfer("files/$id").use { response ->
                response.requireSuccess()
                val input = response.body?.byteStream() ?: throw IOException("附件下载失败")
                tmp.outputStream().use { input.copyTo(it) }
            }
            if (hash(tmp) != id || !tmp.renameTo(target)) {
                tmp.delete()
                throw IOException("附件校验失败")
            }
        }
        return target
    }

    private fun SyncState.mapFiles(transform: (Attachment) -> Attachment) = copy(conversations = conversations.map { c ->
        c.copy(messages = c.messages.filter { it.status in setOf(MessageStatus.DONE,MessageStatus.STOPPED,MessageStatus.ERROR) }
            .map { m -> if (m.attachments.isEmpty()) m else m.copy(attachments = m.attachments.map(transform)) })
    })

    data class Result(val wire: SyncState, val local: SyncState, val missing: Boolean)

    // Called by one serialized worker. The baseline advances only after the local cache is saved.
    suspend fun exchange(snapshot: SyncState): Result = withContext(Dispatchers.IO) {
        val before = base ?: if (file.exists()) wireJson.decodeFromString<SyncState>(file.readText()) else SyncState()
        val remote = transfer("state?since=${before.revision}").use {
            it.requireSuccess()
            if (it.code == 204) before else wireJson.decodeFromString<SyncState>(it.body!!.string())
        }
        val sources = mutableMapOf<String,Attachment>()
        val archived = remote.conversations.flatMap { c -> c.messages.flatMap { it.attachments } }
            .filter { it.uri.startsWith("blob:") }.associateBy { it.id }
        val local = fileLock.withLock {
            snapshot.mapFiles { a ->
                val wire = upload(a, false)
                // Losing the local cache must never delete the last good server copy.
                val backup = archived[a.id]
                if (wire.uri == "missing" && backup != null) backup
                else wire.also { sources[if (it.uri == "missing") it.id else it.uri] = a }
            }
        }
        // A newly initialized or restored database has no record of later deletions.
        val common = if (remote.revision < before.revision) SyncState() else before
        var merged = mergeState(common,local,remote)
        if (merged != remote) {
            val available = mutableSetOf<String>()
            remote.mapFiles { available.add(it.uri); it }
            val needed = mutableSetOf<String>()
            merged.mapFiles { if (it.uri !in available && it.uri != "missing") needed.add(it.uri); it }
            prepare(needed.map { sources.getValue(it) })
            val body = wireJson.encodeToString(merged).toRequestBody(ServerApi.json)
            ServerApi.http.newCall(ServerApi.request("state").put(body).build()).execute().use {
                it.requireSuccess()
                merged = merged.copy(revision = wireJson.parseToJsonElement(it.body!!.string()).jsonObject.getValue("revision").jsonPrimitive.long)
            }
        }
        var missing = false
        val restored = merged.mapFiles { a ->
            if (a.uri == "missing") missing = true
            val source = sources[if (a.uri == "missing") a.id else a.uri]
            if (source != null && (a.uri != "missing" || source.id == a.id)) a.copy(uri = source.uri) else download(a)
        }
        Result(merged, restored, missing)
    }

    suspend fun acknowledge(state: SyncState) = withContext(Dispatchers.IO) {
        if (base?.revision != state.revision) {
            val tmp = File(dir, "sync_base.tmp")
            tmp.writeText(wireJson.encodeToString(state))
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            base = state
        }
    }
}
