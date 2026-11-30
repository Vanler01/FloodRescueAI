package com.example.floodrescue

import com.example.floodrescue.data.ARCHIVE_KEY_ID
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.data.FamilyService
import com.example.floodrescue.data.IncidentService
import com.example.floodrescue.data.Json
import com.example.floodrescue.data.RescuerService
import com.example.floodrescue.data.backend.DemoBackend
import com.example.floodrescue.data.crypto.CryptoBox
import com.example.floodrescue.domain.IncidentDraft
import com.example.floodrescue.domain.TriagePolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ServicesTest {
    private val hatyai = 7.00862 to 100.47471
    private val draft = IncidentDraft(elders = 1, children = 0, bedridden = 1, cannotSelfHelp = 0, totalPeople = 2)

    @Test fun hpke_onlyRecipientsCanOpen_andKeyIdIsBound() {
        val a = CryptoBox.newIdentity(); val b = CryptoBox.newIdentity(); val x = CryptoBox.newIdentity()
        val s = CryptoBox.seal("ยาย 7.0086".toByteArray(), listOf(a.publicKey, b.publicKey))
        assertEquals("ยาย 7.0086", String(CryptoBox.open(s, a)!!))
        assertEquals("ยาย 7.0086", String(CryptoBox.open(s, b)!!))
        assertNull(CryptoBox.open(s, x))
        assertFalse(s.toString().contains("7.0086"))
        val forged = s.copy(recipients = mapOf(x.publicKey.keyId to s.recipients.getValue(a.publicKey.keyId)))
        assertNull("ย้ายกุญแจไปชื่ออื่นแล้วต้องถอดไม่ได้", CryptoBox.open(forged, x))
    }

    @Test fun endToEnd_userToRescuerToFamily_withStatusBack() = runTest {
        val be = DemoBackend(2)
        val rescuer = RescuerService(be, CryptoBox.newIdentity())
        val familyId = CryptoBox.newIdentity()
        val family = FamilyService(be, familyId)
        rescuer.goOnline(7.0120, 100.4700)
        val users = IncidentService(be)
        val c = users.send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null,
            profileShare = mapOf("phone" to "0812345678"), note = "ยายติดเตียง", keepArchive = false, family = listOf(familyId.publicKey))
        assertEquals(1, c.rescuerCount)

        val cases = rescuer.cases().first()
        assertEquals(1, cases.size)
        val p = cases[0].payload
        assertEquals(hatyai.first, p.lat!!, 1e-9)
        assertEquals(mapOf("phone" to "0812345678"), p.profile)
        // ฐานข้อมูลไม่มีพิกัด/ข้อความที่อ่านออก
        val raw = Json.envelope(cases[0].envelope).toString()
        assertFalse(raw.contains("7.00862")); assertFalse(raw.contains("ยาย")); assertFalse(raw.contains("0812345678"))

        rescuer.updateStatus(cases[0], CaseStatus.ACCEPTED)
        assertEquals(CaseStatus.ACCEPTED, users.statuses().first().last().status)
        val fam = family.inbox().first()
        assertEquals(1, fam.size); assertEquals(CaseStatus.ACCEPTED, fam[0].statuses.last().status)

        rescuer.updateStatus(rescuer.cases().first()[0], CaseStatus.RESCUED)
        assertTrue("ปิดเคส → หายจากฐานข้อมูล", rescuer.cases().first().isEmpty())
        assertTrue("โหมดไม่เก็บ → ไม่มีในคลัง", be.archivedIds().isEmpty())
    }

    @Test fun archiveMode_keepsOnlyArchiveKey() = runTest {
        val be = DemoBackend(2)
        val rescuer = RescuerService(be, CryptoBox.newIdentity()).also { it.goOnline(hatyai.first, hatyai.second) }
        IncidentService(be).send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null, emptyMap(), "", keepArchive = true, family = emptyList())
        val case = rescuer.cases().first().single()
        assertTrue(case.envelope.hasArchive)
        rescuer.updateStatus(case, CaseStatus.RESCUED)
        val id = be.archivedIds().single()
        assertEquals(setOf(ARCHIVE_KEY_ID), be.archived(id)!!.sealed.recipients.keys)
        val opened = JSONObject(String(be.openArchived(id)!!))
        assertEquals(hatyai.first, opened.getDouble("lat"), 1e-9)
    }

    @Test fun noRescuerYet_thenRescuerArrives_getsKeyAdded() = runTest {
        val be = DemoBackend(2)
        val users = IncidentService(be)
        val c = users.send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null, emptyMap(), "", false, emptyList())
        assertEquals(0, c.rescuerCount)
        val late = RescuerService(be, CryptoBox.newIdentity()).also { it.goOnline(7.0120, 100.4700) }
        assertTrue("ก่อนห่อกุญแจเพิ่ม เปิดไม่ได้", late.cases().first().isEmpty())
        assertEquals(1, users.refreshRecipients())
        assertEquals("P15: ผู้ช่วยเหลือที่มาทีหลังเปิดได้", 1, late.cases().first().size)
    }

    @Test fun rescuerOffline_removesPresence() = runTest {
        val be = DemoBackend(2)
        val r = RescuerService(be, CryptoBox.newIdentity())
        r.goOnline(hatyai.first, hatyai.second)
        assertEquals(1, be.findRescuers(com.example.floodrescue.domain.Geohash.encode(hatyai.first, hatyai.second)).size)
        r.goOffline()
        assertEquals(0, be.findRescuers(com.example.floodrescue.domain.Geohash.encode(hatyai.first, hatyai.second)).size)
    }

    @Test fun cancel_removesCaseAndDropsKeys() = runTest {
        val be = DemoBackend(2)
        val users = IncidentService(be)
        val c = users.send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null, emptyMap(), "", false, emptyList())
        users.cancel()
        assertNull(users.active.value)
        assertTrue(be.observeIncidents(listOf(c.cell)).first().isEmpty())
    }
}
