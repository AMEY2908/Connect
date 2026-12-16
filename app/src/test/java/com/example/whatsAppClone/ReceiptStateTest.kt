package com.example.whatsAppClone

import com.example.whatsAppClone.viewmodels.Message
import com.example.whatsAppClone.viewmodels.ReceiptState
import com.example.whatsAppClone.viewmodels.receiptState
import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptStateTest {
    @Test fun sentByDefault() = assertEquals(ReceiptState.SENT, Message().receiptState())
    @Test fun delivered() = assertEquals(ReceiptState.DELIVERED, Message(deliveredAt = 123L).receiptState())
    @Test fun readOverridesDelivered() = assertEquals(ReceiptState.READ, Message(deliveredAt = 123L, readAt = 125L).receiptState())
    @Test fun oldMessagesStayReadable() = assertEquals(0L, Message().readAt)
}
