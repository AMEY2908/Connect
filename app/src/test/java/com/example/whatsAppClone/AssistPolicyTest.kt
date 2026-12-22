package com.example.whatsAppClone

import com.example.whatsAppClone.assist.*
import com.example.whatsAppClone.viewmodels.Message
import org.junit.Assert.*
import org.junit.Test

class AssistPolicyTest {
    private val received = Message(senderUid = "otherUid", message = "send notes", id = "privateId")

    @Test fun excludeDeletedFailedAndQueuedText() {
        val lines = listOf(received.copy(deleted = true), received.copy(status = "Failed"),
            received.copy(status = "Queued"), received.copy(message = "  "))
        assertTrue(transcript(lines, "me").isEmpty())
    }

    @Test fun shareOnlyRoleAndContent() {
        val sent = received.copy(senderUid = "myUid", message = "ok")
        assertEquals("Contact: send notes\nMe: ok", transcript(listOf(received, sent), "myUid"))
    }

    @Test fun boundRequestSizeAndKeepNewest() {
        val turns = (1..22).map { received.copy(message = it.toString()) }
        val result = transcript(turns, "me").lines()
        assertEquals(20, result.size)
        assertEquals("Contact: 3", result.first())
        assertEquals("Contact: 22", result.last())
        assertEquals(4000, transcript(turns + received.copy(message = "x".repeat(4000)), "me").length)
    }

    @Test fun structureAndLimitSuggestedTasks() {
        val json = """{"items":["  A ","","A","B","C","D","E"]}"""
        assertEquals(listOf("A", "B", "C", "D"), parseTasks(json))
        assertTrue(runCatching { parseTasks("""{"send":true}""") }.isFailure)
        assertTrue(parseTasks("""{"items":[]}""").isEmpty())
    }

    @Test fun invalidateStaleReviewButAllowReceipts() {
        val snapshot = listOf(received)
        assertTrue(stillCurrent(snapshot, listOf(received.copy(readAt = 200L))))
        assertFalse(stillCurrent(snapshot, listOf(received.copy(deleted = true))))
        assertFalse(stillCurrent(snapshot, listOf(received.copy(message = "edited"))))
        assertFalse(stillCurrent(snapshot, emptyList()))
    }

    @Test fun quotaAndCooldown() {
        assertTrue(canRequest(0, 0, 1))
        assertFalse(canRequest(1, 1, 15000))
        assertTrue(canRequest(9, 1, 15001))
        assertFalse(canRequest(10, 1, 999999))
    }
}
