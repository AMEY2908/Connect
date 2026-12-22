package com.example.whatsAppClone.assist

import com.example.whatsAppClone.viewmodels.Message
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal enum class Tool(val label: String, val instruction: String) {
    SUMMARY("Catch up", "Summarize key decisions and outstanding questions in at most three short bullets."),
    POLISH("Polish draft", "Rewrite the draft in a professional, friendly tone. Preserve its meaning and language. Return only the rewrite."),
    GRAMMAR("Fix grammar", "Correct grammar and spelling in the same language. Return only the corrected draft."),
    TASKS("Find tasks", "Extract up to four concrete action items. Preserve any stated deadlines in the item text. Never invent dates. Return an empty array if none."),
    ASK("Ask about chat", "Answer the separate question briefly from the conversation only. Say when information is missing.")
}

internal fun List<Message>.eligible() = filter { !it.deleted && it.status.isEmpty() && it.message.isNotBlank() }

// Invalidate a review if a source disappears, changes or becomes ineligible.
internal fun stillCurrent(snapshot: List<Message>, history: List<Message>): Boolean {
    val byId = history.associateBy { it.id }
    return snapshot.all { old ->
        val now = byId[old.id]
        now != null && !now.deleted && now.status.isEmpty() &&
            now.message == old.message && now.senderUid == old.senderUid
    }
}

internal fun transcript(messages: List<Message>, me: String): String {
    val lines = mutableListOf<String>()
    var remaining = 4000
    for (m in messages.eligible().takeLast(20).asReversed()) {
        val line = (if (m.senderUid == me) "Me: " else "Contact: ") + m.message
        if (lines.isNotEmpty() && line.length > remaining) break
        val clipped = line.take(remaining)
        lines.add(if (clipped.last().isHighSurrogate()) clipped.dropLast(1) else clipped)
        remaining -= line.length + 1
    }
    return lines.asReversed().joinToString("\n")
}

@Serializable
private data class Tasks(val items: List<String>)

internal fun parseTasks(text: String): List<String> =
    Json.decodeFromString<Tasks>(text).items.map { it.trim() }
        .filter { it.length in 1..500 }.distinct().take(4)

internal fun canRequest(count: Int, previous: Long, now: Long) =
    count in 0 until 10 && (previous == 0L || now - previous >= 15000L)
