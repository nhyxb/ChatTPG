package com.chatgpt.chattpg.data

import com.chatgpt.chattpg.BuildConfig
import com.chatgpt.chattpg.data.model.*
import com.chatgpt.chattpg.transport.CompletionRequest
import com.chatgpt.chattpg.transport.ServerTransport
import com.chatgpt.chattpg.transport.StreamEvent
import com.chatgpt.chattpg.transport.ReplyLookup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URI

class ServerIntegrationTest {
    @get:Rule val files = TemporaryFolder()

    // Opt in with the isolated server/fixture.mjs build values only.
    @Test fun twoIndependentCachesAndLiveChat() = runBlocking {
        assumeTrue(BuildConfig.SERVER_URL == "http://127.0.0.1:18787" && BuildConfig.CLIENT_TOKEN == "fixture-phone")
        ServerTransport().streamCompletion(CompletionRequest("lost","reply","test","你好", emptyList())).first()
        delay(300)
        val recovered = ServerTransport().lookup("lost","reply") as ReplyLookup.Ready
        assertTrue(recovered.content.contains("未连接真实上游"))
        ServerTransport().cancel("lost","reply")
        assertEquals(ReplyLookup.Missing, ServerTransport().lookup("lost","reply"))
        val dir = files.newFolder("phone1")
        val local = File(dir,"attachments").apply { mkdirs() }.resolve("hello world.txt")
        local.writeText("附件测试 🌱")
        val a = Attachment("att", AttachmentKind.FILE,local.toURI().toASCIIString(),local.name,"text/plain",local.length())
        val msg = ChatMessage("user",MessageRole.USER,"你好", attachments=listOf(a))
        val c = Conversation("c","同步联调",listOf(msg))
        val phone1 = ServerSync(dir)
        val phone2 = ServerSync(files.newFolder("phone2"))
        suspend fun ServerSync.exchangeAndCache(s: SyncState): SyncState {
            val result = exchange(s)
            assertFalse(result.missing)
            acknowledge(result.wire)
            return result.local
        }
        val progress = mutableListOf<Int>()
        phone1.preUpload(a) { progress.add(it) }
        assertTrue(progress.isNotEmpty())
        assertEquals(99, progress.last())
        phone1.preUpload(a) { fail("duplicate upload") }
        val events = ServerTransport().streamCompletion(CompletionRequest("c","m","test","你好",emptyList(),phone1.prepare(listOf(a)))).toList()
        assertTrue(events.last() is StreamEvent.Completed)
        assertTrue(events.filterIsInstance<StreamEvent.TextDelta>().joinToString("") { it.delta }.contains("模拟回复"))
        val initial = phone1.exchangeAndCache(SyncState(conversations=listOf(c),settings=AppSettings(fontScale=1.2f)))
        val restored = phone2.exchangeAndCache(SyncState(settings=AppSettings()))
        assertEquals(initial.settings,restored.settings)
        val other = restored.conversations.single()
        val file = File(URI(other.messages.single().attachments.single().uri))
        assertEquals(local.readText(),file.readText())
        assertTrue(file.delete())
        phone2.exchangeAndCache(restored.copy(conversations=listOf(other.copy(title="从另一台改名"))))
        assertTrue(file.exists())
        val merged = ServerSync(dir).exchangeAndCache(initial.copy(conversations=listOf(c.copy(pinned=true))))
        assertEquals("从另一台改名",merged.conversations.single().title)
        assertTrue(merged.conversations.single().pinned)
        phone1.exchangeAndCache(merged.copy(conversations=emptyList()))
        assertTrue(phone2.exchangeAndCache(restored).conversations.isEmpty())
    }
}
