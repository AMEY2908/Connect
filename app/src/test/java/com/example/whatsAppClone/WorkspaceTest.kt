package com.example.whatsAppClone

import com.example.whatsAppClone.workspace.*
import org.junit.Assert.*
import org.junit.Test

class WorkspaceTest {
    private val now = 1800000000000L
    private val task = WorkspaceItem("owner", Kind.TASK, "Review", due = now + 3600000L)

    @Test fun remindersRespectOffsetsAndCompletion() {
        assertNull(task.trigger())
        assertEquals(task.due, task.copy(lead = 0).trigger())
        assertEquals(now + 1800000L, task.copy(lead = 30).trigger())
        assertNull(task.copy(lead = 30, done = true).trigger())
        assertNull(task.copy(lead = 0, due = 0).trigger())
    }

    @Test fun noteCannotSendOrRemind() {
        assertNull(task.copy(kind = Kind.NOTE, lead = 15).trigger())
    }

    @Test fun deferredSendUsesExactSelectedTimestamp() {
        assertEquals(task.due, task.copy(kind = Kind.SEND, lead = 30).trigger())
    }

    @Test fun dashboardCountsOnlyTasksAndSeparatesOverdue() {
        val rows = listOf(task, task.copy(due = 0), task.copy(due = now - 1),
            task.copy(done = true, due = now - 1), task.copy(kind = Kind.NOTE),
            task.copy(kind = Kind.SEND))
        val counts = totals(rows, now)
        assertEquals(Totals(2, 1, 1), counts)
        assertEquals(0.25f, counts.progress, 0.001f)
        assertEquals(0f, totals(emptyList(), now).progress, 0f)
    }

    @Test fun overdueStartsAfterDeadline() {
        assertFalse(task.overdue(task.due))
        assertTrue(task.overdue(task.due + 1))
        assertFalse(task.copy(done = true).overdue(task.due + 1))
    }
}
