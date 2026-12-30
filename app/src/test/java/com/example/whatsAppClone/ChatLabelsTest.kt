package com.example.whatsAppClone

import com.example.whatsAppClone.data.sampleSize
import com.example.whatsAppClone.homescreen.joins
import com.example.whatsAppClone.homescreen.lastSeenLabel
import com.example.whatsAppClone.homescreen.rowTime
import com.example.whatsAppClone.viewmodels.Message
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ChatLabelsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(day: Int, hour: Int, minute: Int) =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test fun lastSeenUsesTheLocalDay() {
        val now = at(30, 18, 40)
        assertEquals("last seen just now", lastSeenLabel(now - 20_000, now, zone))
        assertEquals("last seen today at 00:05", lastSeenLabel(at(30, 0, 5), now, zone))
        assertEquals("last seen yesterday at 23:59", lastSeenLabel(at(29, 23, 59), now, zone))
        assertEquals("last seen 20 Dec, 17:36", lastSeenLabel(at(20, 17, 36), now, zone))
    }

    @Test fun rowTimeShowsTheDayForOlderMessages() {
        val now = at(30, 18, 40)
        assertEquals("18:38", rowTime(at(30, 18, 38), now, zone))
        assertEquals("Yesterday", rowTime(at(29, 9, 0), now, zone))
        assertEquals("22 Dec", rowTime(at(22, 17, 58), now, zone))
    }

    @Test fun groupsOnlyCloseMessagesFromOnePersonOnOneDay() {
        val base = Message("a", "hi", at(30, 10, 0))
        assertTrue(base.joins(base.copy(timeStamp = at(30, 10, 4)), zone))
        assertFalse(base.joins(base.copy(timeStamp = at(30, 10, 6)), zone))
        assertFalse(base.joins(base.copy(senderUid = "b"), zone))
        assertFalse(base.joins(null, zone))
        assertFalse(Message("a", "x", at(29, 23, 59)).joins(Message("a", "y", at(30, 0, 1)), zone))
    }

    @Test fun photosAreSampledWithoutGoingBelowTheTarget() {
        assertEquals(1, sampleSize(300, 300, 320))
        assertEquals(1, sampleSize(600, 900, 320))
        assertEquals(8, sampleSize(4000, 3000, 320))
    }
}
