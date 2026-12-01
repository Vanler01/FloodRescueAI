package com.example.floodrescue

import com.example.floodrescue.data.ARCHIVE_KEY_ID
import com.example.floodrescue.data.ShareMessage
import com.example.floodrescue.data.TrackPos
import com.example.floodrescue.data.Tracking
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.data.trackRecipients
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.3.0 ข้อ e/m: ฟังก์ชันล้วนของการติดตามผู้ช่วยเหลือและข้อความแชร์ */
class TrackShareTest {
    private val now = 1_000_000_000L

    @Test fun shareTextSkipsEmptyLines() {
        assertEquals("a\nc\nd", ShareMessage.build("a", "", "c", "d"))
        assertEquals("a\nb\nhttps://maps.google.com/?q=13.7,100.5\nd", ShareMessage.build("a", "b", ShareMessage.mapsUrl(13.7, 100.5), "d"))
    }
    @Test fun mapsUrlNeedsBothCoords() {
        assertEquals("", ShareMessage.mapsUrl(null, 100.0))
        assertEquals("https://maps.google.com/?q=1.5,2.5", ShareMessage.mapsUrl(1.5, 2.5))
    }
    @Test fun fmtKmMatchesWeb() {
        assertEquals("4.2", Tracking.fmtKm(4.24)); assertEquals("13", Tracking.fmtKm(12.7)); assertEquals("0.0", Tracking.fmtKm(0.0))
    }
    @Test fun viewFreshHasEtaAndProgress() {
        val pos = TrackPos(13.80, 100.50, now - 5_000)
        val v = Tracking.view(pos, 13.75, 100.50, null, now)
        assertNotNull(v.km); assertNull(v.staleMin); assertEquals(v.km, v.firstKm)
        assertEquals(0.0, v.progress!!, 1e-9)
        val closer = Tracking.view(TrackPos(13.775, 100.50, now), 13.75, 100.50, v.firstKm, now)
        assertTrue(closer.progress!! in 0.4..0.6)
    }
    @Test fun viewStaleAfter90s() {
        assertNull(Tracking.view(TrackPos(13.8, 100.5, now - 90_000), 13.75, 100.5, null, now).staleMin)
        assertEquals(1, Tracking.view(TrackPos(13.8, 100.5, now - 91_000), 13.75, 100.5, null, now).staleMin)
        assertEquals(5, Tracking.view(TrackPos(13.8, 100.5, now - 5 * 60_000 - 3_000), 13.75, 100.5, null, now).staleMin)
    }
    @Test fun viewWithoutPositionOrCaseCoordsHasNoNumbers() {
        assertNull(Tracking.view(null, 13.75, 100.5, null, now).km)
        assertNull(Tracking.view(TrackPos(13.8, 100.5, now), null, null, null, now).eta)
    }
    @Test fun archiveNeverGetsLiveTrack() {
        val r = listOf(RecipientKey("k1", "p"), RecipientKey(ARCHIVE_KEY_ID, "p"), RecipientKey("k2", "p"))
        assertEquals(listOf("k1", "k2"), trackRecipients(r).map { it.keyId })
    }
}
