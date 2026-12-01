package com.example.floodrescue

import com.example.floodrescue.data.Envelope
import com.example.floodrescue.data.IncidentPayload
import com.example.floodrescue.data.backend.PresenceInfo
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.data.crypto.Sealed
import com.example.floodrescue.data.apkFileName
import com.example.floodrescue.domain.IncidentDraft
import com.example.floodrescue.domain.TriagePriority
import com.example.floodrescue.notify.NotifyChange
import com.example.floodrescue.notify.diffAlerts
import com.example.floodrescue.notify.notifyText
import com.example.floodrescue.ui.coordinator.CoordCase
import com.example.floodrescue.ui.coordinator.availableByCell
import com.example.floodrescue.ui.coordinator.pickableRescuers
import com.example.floodrescue.ui.coordinator.sortCoordCases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.3.0 ข้อ k/f/g: ฟังก์ชันล้วนของผู้ประสานงาน การแจ้งเตือน และชื่อไฟล์อัปเดต */
class CoordNotifyTest {
    private val key = RecipientKey("k", "p")
    private fun env(id: String, at: Long) = Envelope(id, "w4abc", at, Long.MAX_VALUE, key, Sealed(emptyMap(), "", ""))
    private fun payload(p: TriagePriority) = IncidentPayload(IncidentDraft(), p, 0, false, emptyList(), null, null, 0.0, 0.0, emptyMap(), "", 0L, emptyList())
    private fun case(id: String, at: Long, p: TriagePriority?) = CoordCase(env(id, at), p?.let(::payload))

    @Test fun sortsByPriorityThenAgeAndUndecodableLast() {
        val out = sortCoordCases(listOf(
            case("a", 30, TriagePriority.NORMAL), case("b", 20, TriagePriority.CRITICAL),
            case("c", 10, null), case("d", 10, TriagePriority.CRITICAL), case("e", 5, TriagePriority.HIGH),
        )).map { it.env.id }
        assertEquals(listOf("d", "b", "e", "a", "c"), out)
    }

    @Test fun countsOnlyFreshNonCoordinatorRescuers() {
        val now = 10_000_000L
        val rows = listOf(
            PresenceInfo("c1", "r1", "rescuer", now - 60_000), PresenceInfo("c1", "r2", "rescuer", now - 31 * 60_000),
            PresenceInfo("c1", "co", "coordinator", now), PresenceInfo("c2", "r3", "rescuer", now - 30 * 60_000),
        )
        assertEquals(mapOf("c1" to 1, "c2" to 1), availableByCell(rows, now))
        assertEquals(emptyMap<String, Int>(), availableByCell(emptyList(), now))
    }

    @Test fun pickableKeepsOnlyOnlineRescuers() {
        val now = 10_000_000L
        val rows = listOf(PresenceInfo("c1", "r1", "rescuer", now), PresenceInfo("c1", "co", "coordinator", now), PresenceInfo("c1", "r2", "rescuer", now - 99 * 60_000))
        val found = listOf("r1", "co", "r2", "r9").map { RecipientKey(it, "p") }
        assertEquals(listOf("r1"), pickableRescuers(found, rows, now).map { it.keyId })
    }

    @Test fun firstSnapshotIsSilentThenNewAndChangedAreReported() {
        assertTrue(diffAlerts(null, mapOf("a" to "NEW")).isEmpty())
        val prev = mapOf("a" to "NEW", "b" to "ACCEPTED")
        val cur = mapOf("a" to "NEW", "b" to "EN_ROUTE", "c" to "NEW")
        assertEquals(setOf(NotifyChange("b", false), NotifyChange("c", true)), diffAlerts(prev, cur).toSet())
        assertTrue(diffAlerts(cur, cur).isEmpty())
        assertTrue(diffAlerts(cur, emptyMap()).isEmpty())   // เคสหายไป = ไม่แจ้ง
    }

    @Test fun notificationTextHasOnlyTemplateAndLabel() {
        val t = notifyText("Relative needs help · %1\$s", "Critical")
        assertEquals("Relative needs help · Critical", t)
        assertEquals("Case · Critical", notifyText("Case · %1\$s", "Critical"))
    }

    @Test fun apkFileNameIsSanitised() {
        assertEquals("FloodRescueAI-0.3.0.apk", apkFileName("0.3.0"))
        assertEquals("FloodRescueAI-update.apk", apkFileName("/ "))
        assertFalse(apkFileName("../../evil").contains("/"))   // ไม่มีตัวคั่นโฟลเดอร์ = ออกนอกโฟลเดอร์ไม่ได้
    }
}
