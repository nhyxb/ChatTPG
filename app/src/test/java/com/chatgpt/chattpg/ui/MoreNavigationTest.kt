package com.chatgpt.chattpg.ui

import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.AttachmentKind
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.data.model.Conversation
import com.chatgpt.chattpg.data.model.MessageRole
import com.chatgpt.chattpg.ui.drawer.settleDrawer
import com.chatgpt.chattpg.ui.more.libraryItems
import com.chatgpt.chattpg.ui.more.searchChats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreNavigationTest {
    private val photo = Attachment("a", AttachmentKind.IMAGE, "file:///photo", "照片")
    private val document = Attachment("b", AttachmentKind.FILE, "file:///notes", "笔记")
    private val first = ChatMessage("1", MessageRole.USER, "Kotlin 示例", 1L, listOf(photo, document))
    private val second = first.copy(id = "2", createdAt = 2L, attachments = listOf(
        photo.copy(uri = "", id = "missing"),
        photo.copy(uri = "file:///new", id = "new"),
        photo.copy(id = "copy")
    ))
    private val chats = listOf(
        Conversation("older", "编程", listOf(first), updatedAt = 10L, pinned = true),
        Conversation("newer", "Kotlin", listOf(second), updatedAt = 20L),
        Conversation("hidden", "Kotlin", listOf(first.copy(attachments = listOf(
            document.copy(id = "archived", uri = "file:///hidden")
        ))), archived = true)
    )

    @Test fun matchesTitlesAndMessagesWithoutShowingArchivedChats() {
        assertEquals(listOf("older", "newer"), chats.searchChats("  kOTlin ").map { it.id })
        assertEquals("older", chats.searchChats("编程").single().id)
        assertTrue(chats.searchChats("no match").isEmpty())
    }

    @Test fun libraryUsesNewestCopyAndSkipsUnavailableItems() {
        assertEquals(listOf("new", "copy"), chats.libraryItems(AttachmentKind.IMAGE).map { it.id })
        assertEquals(listOf(document), chats.libraryItems(AttachmentKind.FILE))
        assertTrue(emptyList<Conversation>().libraryItems(AttachmentKind.IMAGE).isEmpty())
    }

    @Test fun shortDragsReturnAndFlingsFollowReleaseDirection() {
        assertFalse(settleDrawer(false, 0.18f, 0.2f))
        assertTrue(settleDrawer(true, 0.8f, -0.2f))
        assertTrue(settleDrawer(false, 0.6f, 0f))
        assertFalse(settleDrawer(true, 0.4f, 0f))
        assertTrue(settleDrawer(false, 0.2f, 2f))
        assertFalse(settleDrawer(true, 0.8f, -2f))
    }
}
