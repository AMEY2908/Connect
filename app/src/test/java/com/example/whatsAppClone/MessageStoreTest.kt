package com.example.whatsAppClone

import com.example.whatsAppClone.data.*
import com.example.whatsAppClone.viewmodels.Message
import org.junit.Assert.*
import org.junit.Test

class MessageStoreTest {
    private val original = Message("a","hello",10,id="key")
    private val queued = Pending("a","b","key","send","hello",stamp=10)

    @Test fun localEchoAndQueueShareOneRow() {
        val merged = mergeMessages(listOf(original),emptyList(),listOf(queued))
        assertEquals("Queued",merged.single().status)
        assertEquals("key",merged.single().id)
    }

    @Test fun unsentMessageSurvivesFailure() {
        val row = mergeMessages(emptyList(),emptyList(),listOf(queued.copy(failed=true))).single()
        assertEquals("Failed",row.status)
        assertEquals("hello",row.message)
    }

    @Test fun hiddenMessagesStayHiddenAfterRefresh() {
        val flag = Flag("a","b","key",true,false)
        assertTrue(mergeMessages(listOf(original),listOf(flag),emptyList()).isEmpty())
    }

    @Test fun tombstonesSuppressReactionsAndQuotes() {
        val row = original.copy(replyTo="old",reactions=mapOf("b" to "👍"),deleted=true)
        val merged = mergeMessages(listOf(row),emptyList(),emptyList()).single()
        assertEquals("Message deleted",merged.message)
        assertTrue(merged.reactions.isEmpty())
        assertTrue(merged.replyTo.isEmpty())
    }

    @Test fun sameTimestampUsesStableKeyOrder() {
        val rows=listOf(original,original.copy(id="a"))
        assertEquals(listOf("a","key"),mergeMessages(rows,emptyList(),emptyList()).map { it.id })
    }
}
