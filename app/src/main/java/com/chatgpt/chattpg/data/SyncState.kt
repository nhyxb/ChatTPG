package com.chatgpt.chattpg.data

import com.chatgpt.chattpg.data.model.AppSettings
import com.chatgpt.chattpg.data.model.Conversation
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

internal val wireJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }

@Serializable
internal data class SyncState(
    val revision: Long = -1,
    val conversations: List<Conversation> = emptyList(),
    val settings: AppSettings? = null,
    val usage: Map<String, Int> = emptyMap()
)

// A deletion only applies to IDs previously seen on that device. Concurrent appends survive.
private fun <T : Any> mergeList(
    before: List<T>, local: List<T>, remote: List<T>, key: (T) -> String,
    combine: (T?, T, T) -> T
): List<T> {
    val old = before.associateBy(key)
    val here = local.associateBy(key)
    val there = remote.associateBy(key)
    return (there.keys + here.keys).mapNotNull { id ->
        val b = old[id]
        val l = here[id]
        val r = there[id]
        when {
            l == b || l == r -> r
            r == b -> l
            l == null || r == null -> null
            else -> combine(b, l, r)
        }
    }
}

private fun mergeSettings(base: JsonElement?, local: JsonElement, remote: JsonElement): JsonElement {
    if (base == local) return remote
    if (local !is JsonObject || remote !is JsonObject) return local
    return JsonObject(local.mapValues { (k,v) ->
        remote[k]?.let { mergeSettings((base as? JsonObject)?.get(k), v, it) } ?: v
    })
}

internal fun mergeState(base: SyncState, local: SyncState, remote: SyncState): SyncState {
    val conversations = mergeList(base.conversations, local.conversations, remote.conversations, { it.id }) { b,l,r ->
        l.copy(
            title = if (l.title == b?.title) r.title else l.title,
            archived = if (l.archived == b?.archived) r.archived else l.archived,
            pinned = if (l.pinned == b?.pinned) r.pinned else l.pinned,
            updatedAt = maxOf(l.updatedAt,r.updatedAt),
            messages = mergeList(b?.messages.orEmpty(), l.messages, r.messages, { it.id }) { old, here, there ->
                if (old != null && here.copy(feedback = old.feedback) == old) there.copy(feedback = here.feedback) else here
            }.sortedBy { it.createdAt }
        )
    }
    val settings = when {
        remote.settings == null -> local.settings
        local.settings == null -> remote.settings
        local.settings == remote.settings || local.settings == base.settings -> remote.settings
        remote.settings == base.settings -> local.settings
        else -> wireJson.decodeFromJsonElement<AppSettings>(mergeSettings(
            wireJson.encodeToJsonElement(base.settings ?: AppSettings()),
            wireJson.encodeToJsonElement(local.settings), wireJson.encodeToJsonElement(remote.settings)
        ))
    }
    return remote.copy(conversations = conversations, settings = settings, usage = remote.usage +
        local.usage.mapValues { (k,v) -> maxOf(v, remote.usage[k] ?: 0) })
}
