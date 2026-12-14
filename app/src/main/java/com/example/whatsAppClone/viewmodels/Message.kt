package com.example.whatsAppClone.viewmodels

data class Message(
    val senderUid: String="",
    val message:String="",
    val timeStamp:Long=0L,
    val id: String = ""
)
