package com.example.whatsAppClone.viewmodels

// The default zero timestamps are important for messages sent before Phase 3.
@kotlinx.serialization.Serializable
data class Message(
    val senderUid: String = "",
    val message: String = "",
    val timeStamp: Long = 0L,
    val deliveredAt: Long = 0L,
    val readAt: Long = 0L,
    val id: String = "",
    val replyTo: String = "",
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val reactions: Map<String, String> = emptyMap(),
    @get:com.google.firebase.database.Exclude val starred: Boolean = false,
    @get:com.google.firebase.database.Exclude val status: String = ""
)

fun Message.displayText(me: String): String = when {
    !deleted -> message
    senderUid == me -> "You deleted this message"
    else -> "This message was deleted"
}
