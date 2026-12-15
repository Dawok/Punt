package app.kickpocket.chat

import app.kickpocket.data.ChatEvent
import app.kickpocket.data.ChatMessage

/** Applies moderation before publishing bounded snapshots to the UI. */
class ChatBuffer(private val capacity: Int = 500) {
    private val messages = LinkedHashMap<String, ChatMessage>()
    private val deleted = LinkedHashSet<String>()
    private var moderationRevision = 0L
    private var version = 0L

    init { require(capacity > 0) }

    @Synchronized
    fun apply(event: ChatEvent) {
        when (event) {
            is ChatEvent.Message -> {
                val message = event.message
                if (message.id in deleted || message.id in messages) return
                messages[message.id] = message
                while (messages.size > capacity) messages.remove(messages.keys.first())
            }
            is ChatEvent.Delete -> {
                deleted.add(event.messageId)
                while (deleted.size > capacity) deleted.remove(deleted.first())
                messages.remove(event.messageId)
            }
            is ChatEvent.Ban -> {
                moderationRevision++
                // A ban removes existing messages; subsequent messages can be valid after an unban.
                messages.entries.removeAll { it.value.userId == event.userId }
            }
            ChatEvent.Clear -> {
                moderationRevision++
                messages.clear()
                deleted.clear()
            }
        }
        version++
    }

    data class HistoryStart(val lastId: String?, val revision: Long)

    @Synchronized fun beginHistory() = HistoryStart(messages.keys.lastOrNull(), moderationRevision)

    /** Insert missed messages before events received while the request was in flight. */
    @Synchronized
    fun mergeHistory(start: HistoryStart, history: List<ChatMessage>) {
        if (start.revision != moderationRevision || history.isEmpty()) return
        val current = messages.values.toList()
        val boundary = if (start.lastId == null) 0 else {
            val index = current.indexOfLast { it.id == start.lastId }
            if (index < 0) return
            index + 1
        }
        val added = history.filter { it.id !in deleted && it.id !in messages }.distinctBy { it.id }
        if (added.isEmpty()) return
        val merged = current.take(boundary) + added + current.drop(boundary)
        messages.clear()
        merged.takeLast(capacity).forEach { messages[it.id] = it }
        version++
    }

    @Synchronized fun snapshot(): Pair<Long, List<ChatMessage>> = version to messages.values.toList()
}

