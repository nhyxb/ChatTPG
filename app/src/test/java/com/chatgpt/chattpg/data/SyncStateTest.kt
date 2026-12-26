package com.chatgpt.chattpg.data

import com.chatgpt.chattpg.data.model.*
import org.junit.Assert.*
import org.junit.Test

class SyncStateTest {
    private val first = ChatMessage("1", MessageRole.USER, "hi", createdAt = 1)
    private val c = Conversation("chat", "hi", listOf(first), updatedAt = 1)
    private val base = SyncState(1, listOf(c), AppSettings())
    private fun state(conv: Conversation) = base.copy(conversations = listOf(conv))

    @Test fun concurrentAppendAndRename() {
        val a = state(c.copy(pinned = true, messages = listOf(first, first.copy(id="2", createdAt=2))))
        val b = state(c.copy(title = "renamed", messages = listOf(first, first.copy(id="3", createdAt=3))))
        val merged = mergeState(base,a,b).conversations.single()
        assertEquals("renamed", merged.title)
        assertTrue(merged.pinned)
        assertEquals(listOf("1","2","3"),merged.messages.map { it.id })
    }
    @Test fun clearedHistoryDoesNotDeleteUnseenRecords() {
        val other = c.copy(id="new")
        val server = base.copy(conversations = listOf(c,other))
        assertEquals(listOf(other),mergeState(base,SyncState(),server).conversations)
        assertEquals(listOf(other),mergeState(base,server,SyncState()).conversations)
        assertEquals(server.conversations,mergeState(SyncState(),SyncState(),server).conversations)
    }
    @Test fun settingsAndUsageMergeIndependently() {
        val local = base.copy(settings=AppSettings(persona=PersonaConfig(nickname="A")), usage=mapOf("one" to 3))
        val remote = base.copy(settings=AppSettings(fontScale=1.2f,persona=PersonaConfig(occupation="B")),usage=mapOf("one" to 1,"two" to 7))
        val merged = mergeState(base,local,remote)
        assertEquals(AppSettings(fontScale=1.2f,persona=PersonaConfig(nickname="A",occupation="B")),merged.settings)
        assertEquals(mapOf("one" to 3,"two" to 7),merged.usage)
    }
    @Test fun preserveInFlightReplyAndRemoveDeletedMessage() {
        val live = first.copy(id="2",createdAt=2,role=MessageRole.ASSISTANT,status=MessageStatus.STREAMING)
        val local = state(c.copy(messages=listOf(first,live)))
        val remote = state(c.copy(messages=emptyList()))
        assertEquals(listOf(live),mergeState(base,local,remote).conversations.single().messages)
    }
    @Test fun legacyCredentialsNeverLeaveDevice() {
        val old = wireJson.decodeFromString<AppSettings>("""{"transport":{"endpoint":"http://old","token":"secret"}}""")
        assertFalse(wireJson.encodeToString(AppSettings.serializer(),old).contains("transport"))
    }
}
