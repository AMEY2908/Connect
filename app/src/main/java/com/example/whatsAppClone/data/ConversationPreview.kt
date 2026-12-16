package com.example.whatsAppClone.data

import com.example.whatsAppClone.homescreen.ChatList
import com.example.whatsAppClone.viewmodels.Message

data class ConversationPreview(
    val user: ChatList,
    val lastMessage: Message? = null,
    val unreadCount: Int = 0
)
