package com.example.floodrescue

import com.example.floodrescue.data.ARCHIVE_KEY_ID
import com.example.floodrescue.data.CASE_TTL_MS
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.data.FamilyService
import com.example.floodrescue.data.IncidentService
import com.example.floodrescue.data.Json
import com.example.floodrescue.data.RescuerService
import com.example.floodrescue.data.backend.DemoBackend
import com.example.floodrescue.data.crypto.CryptoBox
import com.example.floodrescue.domain.Geohash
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
        assertEquals("ผู้ใช้ยังเห็นสถานะสุดท้ายหลังผู้ช่วยเหลือปิดเคส", CaseStatus.RESCUED, users.statuses().first().last().status)
        be.clearStatus(c.id); users.finish()
        assertTrue("ผู้ใช้ปิดเคส → ซองสถานะถูกลบ", be.observeStatus(c.id).first().isEmpty())
        assertNull(users.active.value)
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

    @Test fun malformedCase_isSkipped_notCrash() = runTest {
        val be = DemoBackend(2)
        val me = CryptoBox.newIdentity()
        val r = RescuerService(be, me).also { it.goOnline(hatyai.first, hatyai.second) }
        val cell = com.example.floodrescue.domain.Geohash.encode(hatyai.first, hatyai.second)
        val bad = CryptoBox.seal("{}".toByteArray(), listOf(me.publicKey))   // ถอดได้ แต่ JSON ผิดรูปแบบ
        val env = com.example.floodrescue.data.Envelope("bad1", cell, 0, Long.MAX_VALUE, me.publicKey, bad)
        be.publishIncident(env, emptyList())
        assertTrue(r.cases().first().isEmpty())
    }

    @Test fun badFamilyKey_doesNotBreakSos() = runTest {
        val be = DemoBackend(2)
        val fake = com.example.floodrescue.data.crypto.RecipientKey("a", "b")
        val c = IncidentService(be).send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null, emptyMap(), "", false, listOf(fake))
        assertEquals(0, c.familyCount)
    }

    @Test fun noLocationNoFamily_throwsClearError() = runTest {
        val be = DemoBackend(2)
        try { IncidentService(be).send(draft, TriagePolicy.evaluate(draft), null, null, null, emptyMap(), "", false, emptyList()); fail() }
        catch (e: com.example.floodrescue.data.NoDestinationException) { }
    }

    @Test fun doubleSend_returnsSameCase() = runTest {
        val be = DemoBackend(2)
        val s = IncidentService(be)
        val a = s.send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null, emptyMap(), "", false, emptyList())
        val b = s.send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null, emptyMap(), "", false, emptyList())
        assertEquals(a.id, b.id)
    }

    @Test fun restoreAfterProcessDeath_keepsCaseAndStatus() = runTest {
        val be = DemoBackend(2)
        var saved: Pair<String, com.example.floodrescue.data.crypto.Identity>? = null
        val store = object : com.example.floodrescue.data.CaseStore {
            override suspend fun save(json: String, caseKey: com.example.floodrescue.data.crypto.Identity) { saved = json to caseKey }
            override suspend fun load() = saved
            override suspend fun clear() { saved = null }
        }
        val rescuer = RescuerService(be, CryptoBox.newIdentity()).also { it.goOnline(hatyai.first, hatyai.second) }
        val c = IncidentService(be, store = store).send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null, emptyMap(), "", false, emptyList())
        rescuer.updateStatus(rescuer.cases().first().single(), CaseStatus.ACCEPTED)
        val revived = IncidentService(be, store = store)   // จำลองแอปถูกปิดแล้วเปิดใหม่
        revived.restore()
        assertEquals(c.id, revived.active.value!!.id)
        assertEquals(CaseStatus.ACCEPTED, revived.statuses().first().last().status)
        assertTrue(revived.cancel())
        assertTrue(be.observeIncidents(listOf(c.cell)).first().isEmpty())
    }

    @Test fun openCase_neverExpires_ownerExtendsBefore24h() = runTest {
        var now = 1_000_000_000_000L
        val be = DemoBackend(2) { now }
        val rescuer = RescuerService(be, CryptoBox.newIdentity()).also { it.goOnline(hatyai.first, hatyai.second) }
        val users = IncidentService(be, clock = { now })
        val c = users.send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null, emptyMap(), "", false, emptyList())
        assertFalse("ยังเหลือเกิน 12 ชม. ไม่ต้องต่อ", users.extendIfNeeded())
        now += 13 * 3600_000L
        assertTrue(users.extendIfNeeded())
        assertEquals(now + CASE_TTL_MS, users.active.value!!.envelope.expiresAt)
        now += 30 * 3600_000L                                                   // เจ้าของเคสมือถือดับ ไม่ได้ต่ออายุ
        assertEquals("ช่วยยังไม่สำเร็จ → ผู้ช่วยเหลือยังเห็นเคส", 1, rescuer.cases().first().size)
        rescuer.updateStatus(rescuer.cases().first().single(), CaseStatus.RESCUED)
        assertTrue("ช่วยสำเร็จ → ลบทันที", rescuer.cases().first().isEmpty())
        assertEquals(c.id, users.active.value!!.id)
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

    /** finding บอทรอบ 1 ข้อ 1: ผู้ส่งปิดแอปแล้ว ผู้ช่วยเหลือที่มาทีหลังต้องได้กุญแจจากผู้ช่วยเหลือคนแรก */
    @Test fun lateRescuer_getsKeyFromEarlyRescuer_whenOwnerAppClosed() = runTest {
        val be = DemoBackend(2)
        val early = RescuerService(be, CryptoBox.newIdentity())
        early.goOnline(7.0120, 100.4700)
        IncidentService(be).send(draft, TriagePolicy.evaluate(draft), hatyai.first, hatyai.second, null,
            profileShare = emptyMap(), note = "ติดหลังคา", keepArchive = false, family = emptyList())
        // ผู้ส่งไม่เรียก refreshRecipients อีก (ปิดแอป)
        val late = RescuerService(be, CryptoBox.newIdentity())
        late.goOnline(7.0120, 100.4700)
        assertEquals("ก่อนแชร์: คนมาทีหลังยังถอดไม่ได้", 0, late.cases().first().size)
        val cells = Geohash.neighbors9(Geohash.encode(7.0120, 100.4700, 5))
        val outsider = RescuerService(be, CryptoBox.newIdentity())
        assertEquals("คนที่ถอดไม่ได้ ห่อต่อไม่ได้", 0, outsider.shareWithNewRescuers(be.observeIncidents(cells).first()))
        assertEquals(1, early.shareWithNewRescuers(be.observeIncidents(cells).first()))
        val got = late.cases().first()
        assertEquals(1, got.size)
        assertEquals("ติดหลังคา", got[0].payload.note)
        assertEquals("รอบสอง: ไม่เขียนซ้ำ", 0, early.shareWithNewRescuers(be.observeIncidents(cells).first()))
    }
}
