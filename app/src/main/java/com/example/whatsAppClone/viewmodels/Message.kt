package com.example.whatsAppClone.viewmodels

// The default zero timestamps are important for messages sent before Phase 3.
data class Message(
    val senderUid: String = "",
    val message: String = "",
    val timeStamp: Long = 0L,
    val deliveredAt: Long = 0L,
    val readAt: Long = 0L,
    val id: String = ""
)
