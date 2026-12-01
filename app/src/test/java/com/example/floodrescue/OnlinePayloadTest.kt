package com.example.floodrescue

import com.example.floodrescue.data.backend.OnlinePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** สถิติออนไลน์ไม่ระบุตัวตน: ฟิลด์เท่านี้ ไม่มี uid/พิกัดละเอียด */
class OnlinePayloadTest {
    @Test fun fieldsAndZoneTruncation() {
        val o = OnlinePayload.build("0.3.0", "th", "w2c8k", 7L)
        assertEquals(mapOf("p" to "android", "v" to "0.3.0", "l" to "th", "z" to "w2c", "t" to 7L), o)
    }
    @Test fun noZoneNoKeyAndNoExtras() {
        val o = OnlinePayload.build("0.3.0", "zh-Hans", null, 1L)
        assertEquals(setOf("p", "v", "l", "t"), o.keys)
        assertFalse(OnlinePayload.build("1", "en", "aaa", 1L).containsKey("z"))   // 'a' is not a geohash char
        assertFalse(OnlinePayload.build("1", "en", "w2", 1L).containsKey("z"))
    }
    @Test fun sidIs20HexAndFresh() {
        val a = OnlinePayload.newSid(); val b = OnlinePayload.newSid()
        assertTrue(Regex("^[0-9a-f]{20}$").matches(a))
        assertNotEquals(a, b)
    }
}
