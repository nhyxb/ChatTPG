package com.chatgpt.chattpg.ui

import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.data.model.Conversation
import com.chatgpt.chattpg.data.model.MessageRole
import com.chatgpt.chattpg.ui.chat.ChatUiState
import com.chatgpt.chattpg.ui.chat.editMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import com.chatgpt.chattpg.data.model.MessageStatus
import com.chatgpt.chattpg.transport.ReplyLookup
import com.chatgpt.chattpg.ui.chat.recovered

class StreamUpdateTest {
    private val prompt = ChatMessage("p", MessageRole.USER, "问题")
    private val reply = ChatMessage("r", MessageRole.ASSISTANT, "回", feedback = 1)
    private val chat = Conversation("c", "当前", listOf(prompt, reply), updatedAt = 9L)
    private val other = Conversation("o", "其他")
    private val state = ChatUiState(conversations = listOf(other, chat))

    @Test fun recoveryReplacesPartialTextAndCannotOverrideTerminalMessages() {
        val ready = ReplyLookup.Ready("回复", emptyList(), null)
        val partial = reply.copy(status = MessageStatus.STREAMING)
        val done = partial.recovered(ready)
        assertEquals(reply.copy(content = "回复"), done)
        assertSame(done, done.recovered(ready))
        val stopped = partial.copy(status = MessageStatus.STOPPED)
        assertSame(stopped, stopped.recovered(ready))
    }

    @Test fun usesMessageIdAfterSyncAndKeepsEarlierSnapshotsUnchanged() {
        for (hint in listOf(1, 0, 10)) {
            val result = state.editMessage("c", "r", indexHint = hint) { it.copy(content = "回答") }
            assertSame(other, result.conversations.first())
            val updated = result.conversations.last()
            assertSame(prompt, updated.messages.first())
            assertEquals(reply.copy(content = "回答"), updated.messages.last())
            assertEquals(9L, updated.updatedAt)
            assertEquals("回", state.conversations.last().messages.last().content)
        }
    }

    @Test fun delayedEventsCannotResurrectDeletedMessagesOrConversations() {
        assertSame(state, state.editMessage("c", "deleted", indexHint = 1) { error("wrong message") })
        assertSame(state, state.editMessage("deleted", "r", indexHint = 1) { error("wrong chat") })
    }
}
