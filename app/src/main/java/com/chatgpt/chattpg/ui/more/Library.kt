package com.chatgpt.chattpg.ui.more

import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.AttachmentKind
import com.chatgpt.chattpg.data.model.Conversation

internal fun List<Conversation>.searchChats(query: String): List<Conversation> {
    val term = query.trim()
    return filter { chat ->
        !chat.archived && (term.isEmpty() || chat.title.contains(term, ignoreCase = true) ||
            chat.messages.any { it.content.contains(term, ignoreCase = true) })
    }.sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt })
}

internal fun List<Conversation>.libraryItems(kind: AttachmentKind): List<Attachment> =
    asSequence().filterNot { it.archived }
        .flatMap { it.messages }
        .filter { it.attachments.isNotEmpty() }
        .sortedByDescending { it.createdAt }
        .flatMap { it.attachments }
        .filter { it.kind == kind && it.uri.isNotBlank() }
        .distinctBy { it.uri }
        .toList()
