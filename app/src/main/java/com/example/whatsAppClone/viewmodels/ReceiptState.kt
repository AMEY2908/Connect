package com.example.whatsAppClone.viewmodels

enum class ReceiptState { SENT, DELIVERED, READ }
fun Message.receiptState(): ReceiptState = when {
    readAt > 0L -> ReceiptState.READ
    deliveredAt > 0L -> ReceiptState.DELIVERED
    else -> ReceiptState.SENT
}
