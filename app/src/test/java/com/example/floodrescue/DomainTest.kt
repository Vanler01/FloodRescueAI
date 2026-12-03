package com.example.floodrescue

import com.example.floodrescue.domain.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

/** พอร์ตชุดเดียวกับ webapp/tests/core.test.js (v0.1.0) */
class DomainTest {
    data class Case(val text: String, val expect: Map<String, Any?>)

    private val cases = listOf(
        Case("ยายติดเตียง น้ำถึงเอว", mapOf("elders" to 1, "bedridden" to 1, "water" to 3)),
        Case("มีเด็ก 2 คน กับผู้สูงอายุ 1 คน", mapOf("children" to 2, "elders" to 1)),
        Case("ลูกสามคน น้ำถึงอกแล้ว", mapOf("children" to 3, "water" to 4)),
        Case("ตาเป็นเบาหวาน ต้องฟอกไต", mapOf("elders" to 1, "diseases" to listOf("เบาหวาน", "ฟอกไต"))),
        Case("อยู่ทั้งหมด 5 คน น้ำถึงหลังคา", mapOf("totalPeople" to 5, "water" to 5)),
        Case("ปู่กับย่าเดินไม่ได้", mapOf("elders" to 2, "cannotSelfHelp" to 1)),
        Case("มีทารก 1 คน แม่ลูกอ่อน", mapOf("children" to 2)),
        Case("คนแก่ 2 คน เป็นความดันกับหัวใจ", mapOf("elders" to 2, "diseases" to listOf("ความดัน", "โรคหัวใจ"))),
        Case("น้ำถึงเข่า ไม่มีคนป่วย", mapOf("water" to 2, "bedridden" to 0)),
        Case("หลาน 4 คน กับยาย", mapOf("children" to 4, "elders" to 1)),
        Case("ผู้ป่วยอัมพาตหนึ่งคน", mapOf("bedridden" to 1)),
        Case("มีคนท้องแก่ ใกล้คลอด", mapOf("diseases" to listOf("ตั้งครรภ์"))),
        Case("พ่อขาหักเดินไม่ไหว", mapOf("cannotSelfHelp" to 1)),
        Case("ลูก 2 ขวบ หนึ่งคน", mapOf("children" to 1)),
        Case("อยู่บ้านสีฟ้า ตรงข้ามวัดใหม่", mapOf("landmark" to Regex("บ้านสีฟ้า"))),
        Case("น้ำขึ้นถึงชั้นสองแล้ว มี 3 คน", mapOf("water" to 4, "totalPeople" to 3)),
        Case("ยายใช้ออกซิเจนตลอด", mapOf("elders" to 1, "diseases" to listOf("ต้องใช้ออกซิเจน"))),
        Case("มีเด็กเล็กสองคน หอบหืด", mapOf("children" to 2, "diseases" to listOf("หอบหืด"))),
        Case("ตามหาคนช่วย น้ำถึงข้อเท้า", mapOf("elders" to null, "water" to 1)),
        Case("คนตาบอด 1 คน", mapOf("cannotSelfHelp" to 1)),
        Case("ย่าติดเตียง ปู่เป็นเบาหวาน หลานสองคน", mapOf("elders" to 2, "bedridden" to 1, "children" to 2, "diseases" to listOf("เบาหวาน"))),
        Case("รวม 7 คน มีผู้สูงอายุ 3 คน", mapOf("totalPeople" to 7, "elders" to 3)),
        Case("๒ คน น้ำถึงเอว", mapOf("water" to 3)),
        Case("เด็ก ๓ คน", mapOf("children" to 3)),
        Case("มีคนหมดสติ", mapOf("cannotSelfHelp" to 1)),
        Case("น้ำถึงคอแล้ว ช่วยด้วย", mapOf("water" to 4)),
        Case("ลูกเล็ก 1 คน กับคนชรา 1 คน", mapOf("children" to 1, "elders" to 1)),
        Case("มีคนเป็นลมชัก", mapOf("diseases" to listOf("ลมชัก"))),
        Case("อยู่คนเดียว", mapOf("elders" to null, "children" to null)),
        Case("ใช้รถเข็น น้ำถึงเอว", mapOf("cannotSelfHelp" to 1, "water" to 3)),
        Case("ตายายสองคนอยู่บ้าน", mapOf("elders" to 2)),
        Case("บ้านอยู่ใกล้โรงเรียน มีมะเร็ง", mapOf("diseases" to listOf("มะเร็ง"), "landmark" to Regex("ใกล้โรงเรียน"))),
        Case("เด็กสี่คน ผู้ใหญ่สองคน รวม 6 คน", mapOf("children" to 4, "totalPeople" to 6)),
        Case("ผู้สูงอายุสองคนเดินไม่ได้", mapOf("elders" to 2, "cannotSelfHelp" to 1)),
        Case("ลูกอ่อน 1 คน น้ำถึงอก", mapOf("children" to 1, "water" to 4)),
        Case("คุณยายป่วยติดเตียง เป็นโรคไต", mapOf("elders" to 1, "bedridden" to 1, "diseases" to listOf("โรคไต"))),
        Case("หลานสาม ยายหนึ่ง", mapOf("children" to 3, "elders" to 1)),
        Case("ตาของฉันมองไม่เห็น", mapOf("elders" to 1)),
        Case("ไม่มีใครป่วย น้ำถึงเข่า อยู่ 2 คน", mapOf("water" to 2, "totalPeople" to 2)),
        Case("มีเด็กทารกและแม่ น้ำท่วมถึงเอว", mapOf("water" to 3)),
    )

    private fun field(d: IncidentDraft, k: String): Any? = when (k) {
        "elders" -> d.elders; "children" -> d.children; "bedridden" -> d.bedridden; "cannotSelfHelp" -> d.cannotSelfHelp
        "totalPeople" -> d.totalPeople; "water" -> d.water; "landmark" -> d.landmark; "diseases" -> d.diseases
        else -> error(k)
    }

    @Test fun keywordExtractor_accuracyAtLeast85() {
        assertTrue("ต้องมี ≥ 40 ประโยค", cases.size >= 40)
        var ok = 0; var total = 0
        for (c in cases) {
            val d = KeywordExtractor.extract(c.text).validated()
            for ((k, v) in c.expect) {
                total++
                val got = field(d, k)
                val good = when (v) {
                    is Regex -> v.containsMatchIn(got as String)
                    is List<*> -> v.all { it in (got as List<*>) }
                    else -> got == v
                }
                if (good) ok++ else println("  · \"${c.text}\" $k: ได้ $got คาด $v")
            }
        }
        println("KeywordExtractor: ${cases.size} ประโยค · $ok/$total = ${"%.1f".format(ok * 100.0 / total)}%")
        assertTrue(ok.toDouble() / total >= 0.85)
    }

    @Test fun validate_badValuesBecomeUnknown() {
        val d = IncidentDraft(elders = -3, water = 99, children = 51).validated()
        assertNull(d.elders); assertNull(d.water); assertNull(d.children)
    }

    @Test fun piiScrubber_removesNamePhoneHouse() {
        val s = PiiScrubber.scrub("ชื่อสมชาย เบอร์ 081-234-5678 บ้านเลขที่ 12/3 ซอยวัดใหม่ ยายติดเตียง")
        listOf("สมชาย", "081", "12/3", "วัดใหม่").forEach { assertFalse(it, s.contains(it)) }
        assertTrue(s.contains("ติดเตียง"))
        val s2 = PiiScrubber.scrub("+66 81 234 5678 คุณมาลี")
        assertFalse(s2.contains("มาลี")); assertFalse(s2.contains("234 5678"))
    }

    @Test fun piiScrubber_thaiDigitsIdAndAddress() {
        val s = PiiScrubber.scrub("โทร ๐๘๑๒๓๔๕๖๗๘ บัตร 1103700012346 บ้าน 12/3 หมู่บ้านสุขใจ ถนนสุขุมวิท ยายติดเตียง")
        listOf("๐๘๑", "1103700012346", "12/3", "สุขใจ", "สุขุมวิท").forEach { assertFalse(it, s.contains(it)) }
        assertTrue(s.contains("ยายติดเตียง"))
    }

    @Test fun triage_case205IsCritical() {
        val t = TriagePolicy.evaluate(IncidentDraft(elders = 1, children = 1, bedridden = 1, cannotSelfHelp = 0, diseases = listOf("เบาหวาน"), totalPeople = 3))
        assertEquals(205, t.score); assertEquals(TriagePriority.CRITICAL, t.priority)
    }

    @Test fun triage_allUnknownIsAtLeastHigh() {
        val t = TriagePolicy.evaluate(IncidentDraft())
        assertEquals(TriagePriority.HIGH, t.priority); assertTrue(t.incomplete)
    }

    @Test fun triage_noRiskIsNormal() {
        val t = TriagePolicy.evaluate(IncidentDraft(elders = 0, children = 0, bedridden = 0, cannotSelfHelp = 0, totalPeople = 1))
        assertEquals(TriagePriority.NORMAL, t.priority); assertEquals(5, t.score)
    }

    @Test fun triageV2_hazardsRaisePriority_andNoHazardEqualsV1() {
        val base = IncidentDraft(elders = 0, children = 0, bedridden = 0, cannotSelfHelp = 0, totalPeople = 1)
        assertEquals(5, TriagePolicy.evaluate(base).score)                          // ไม่มีปุ่มลัด = เท่า v1
        val med = TriagePolicy.evaluate(base.copy(hazards = listOf("medical")))
        assertEquals(TriagePriority.CRITICAL, med.priority); assertEquals(95, med.score)
        assertEquals(TriagePriority.HIGH, TriagePolicy.evaluate(base.copy(hazards = listOf("electric"))).priority)
        assertEquals(TriagePriority.HIGH, TriagePolicy.evaluate(base.copy(hazards = listOf("snake"))).priority)
        val pet = TriagePolicy.evaluate(base.copy(hazards = listOf("pet")))
        assertEquals(TriagePriority.NORMAL, pet.priority); assertEquals(15, pet.score)
        assertEquals(listOf("snake"), base.copy(hazards = listOf("snake", "snake", "bogus")).validated().hazards)
    }

    @Test fun draftJson_hazardsRoundTrip_andOldEnvelopeWithoutField() {
        val d = IncidentDraft(elders = 1, hazards = listOf("electric", "pet"))
        assertEquals(listOf("electric", "pet"), com.example.floodrescue.data.Json.draft(com.example.floodrescue.data.Json.draft(d)).hazards)
        val old = com.example.floodrescue.data.Json.draft(d).apply { remove("hazards") }    // ซอง v0.2.1
        assertEquals(emptyList<String>(), com.example.floodrescue.data.Json.draft(old).hazards)
    }

    @Test fun geohash_knownValueAndNeighbors() {
        assertEquals("u4pru", Geohash.encode(57.64911, 10.40744, 5))
        assertEquals(9, Geohash.neighbors9("w4rq8").size)
    }

    @Test fun chain_sixSituations() = runTest {
        val text = "ชื่อสมชาย 0812345678 ยายติดเตียง น้ำถึงเอว"
        val nano = object : OnDeviceLlm { override fun isAvailable() = true; override suspend fun extract(text: String) = KeywordExtractor.extract(text).copy(source = "nano") }
        fun chain(down: Boolean = false, onDevice: OnDeviceLlm = NoOnDeviceLlm) = ExtractorChain(MockCloudExtractor(1, { down }), onDevice)
        assertEquals("cloud (mock)", chain().run(text, AiLevel.CLOUD_FULL, true).draft.source)
        val c = chain(onDevice = nano).run(text, AiLevel.CLOUD_SCRUBBED, true)
        assertEquals("cloud (mock)", c.draft.source)
        assertFalse(c.cloudPayload!!.contains("สมชาย")); assertFalse(c.cloudPayload!!.contains("0812345678"))
        assertEquals("nano", chain(onDevice = nano).run(text, AiLevel.CLOUD_FULL, false).draft.source)
        assertEquals("nano", chain(onDevice = nano).run(text, AiLevel.LOCAL, true).draft.source)
        assertEquals("keyword", chain().run(text, AiLevel.LOCAL, true).draft.source)
        assertEquals("keyword", chain(down = true).run(text, AiLevel.CLOUD_FULL, true).draft.source)
        assertEquals("manual", chain().run("", AiLevel.CLOUD_FULL, true).draft.source)
        assertNull("LOCAL ไม่ส่งอะไรออก", chain().run(text, AiLevel.LOCAL, true).cloudPayload)
    }

    @Test fun chain_slowCloudFallsBack() = runTest {
        val r = ExtractorChain(MockCloudExtractor(10_000), timeoutMs = 100).run("ยายติดเตียง", AiLevel.CLOUD_FULL, true)
        assertEquals("keyword", r.draft.source); assertTrue(r.trace.any { it.contains("ช้าเกิน") })
    }

    @Test fun updatePolicy_fourStates() {
        val cfg = AppConfig("0.3.0", latestVersionCode = 5, minSupportedVersionCode = 2, criticalVersionCode = 4, downloadUrl = "https://example.org/a.apk")
        assertEquals(UpdateState.FORCE, UpdatePolicy.evaluate(1, cfg))
        assertEquals(UpdateState.CRITICAL, UpdatePolicy.evaluate(3, cfg))
        assertEquals(UpdateState.AVAILABLE, UpdatePolicy.evaluate(4, cfg))
        assertEquals(UpdateState.UP_TO_DATE, UpdatePolicy.evaluate(5, cfg))
        assertEquals("ไม่รู้ค่า server = ไม่บล็อก", UpdateState.UP_TO_DATE, UpdatePolicy.evaluate(1, null))
        assertEquals("ไม่มีลิงก์ดาวน์โหลด = ไม่บังคับ แค่เตือน", UpdateState.CRITICAL, UpdatePolicy.evaluate(1, cfg.copy(downloadUrl = "")))
        assertEquals("min > latest (ตั้งค่าผิด) = ไม่บังคับ", UpdateState.CRITICAL, UpdatePolicy.evaluate(1, cfg.copy(minSupportedVersionCode = 9)))
    }

    @Test fun consentGate_requiredAndSharing() {
        val req = ConsentItem.entries.filter { it.required }.toSet()
        val p = Profile(name = "สมชาย", phone = "0812345678", address = "12/3", diseases = "เบาหวาน")
        val r = ConsentRecord(POLICY_VERSION, req + ConsentItem.SHARE_PHONE, 0, "r", "i")
        assertTrue(ConsentGate.isValid(r))
        assertFalse("ขาดข้อบังคับ", ConsentGate.isValid(r.copy(granted = setOf(ConsentItem.POLICY))))
        assertFalse("นโยบายเปลี่ยนเวอร์ชัน → ถามใหม่", ConsentGate.isValid(r.copy(policyVersion = POLICY_VERSION - 1)))
        val share = ConsentGate.shareableProfile(r, p)
        assertEquals(mapOf("phone" to "0812345678"), share)   // ไม่ได้ยินยอมชื่อ/ที่อยู่/สุขภาพ → ไม่แนบ
        assertEquals(AiLevel.LOCAL, ConsentGate.aiLevel(r))
        assertEquals(AiLevel.LOCAL, ConsentGate.aiLevel(r.copy(granted = req + ConsentItem.AI_CLOUD_FULL))) // FULL ต้องมี SCRUBBED ก่อน
        assertEquals(AiLevel.CLOUD_FULL, ConsentGate.aiLevel(r.copy(granted = req + ConsentItem.AI_CLOUD_FULL + ConsentItem.AI_CLOUD_SCRUBBED)))
        val receipt = ConsentGate.receiptOf(r.copy(granted = req + ConsentItem.SHARE_NAME), "0.2.0")
        assertFalse("ใบรับไม่มีชื่อ", receipt.toString().contains("สมชาย"))
    }
}

class PairQrTest {
    @org.junit.Test fun pairLink_roundTrip_andLegacy() {
        val pub = "s707uK3eRrStCjIIryn+HJk0aJsSZ3zgGq/0FMq2nSU="
        val link = com.example.floodrescue.ui.user.pairQrText("https://x.web.app", "Mu4a7yuiMp", pub)
        org.junit.Assert.assertTrue(link.startsWith("https://x.web.app/#pair=Mu4a7yuiMp."))
        org.junit.Assert.assertFalse("ลิงก์ต้องไม่มี + / =", link.substringAfter("#pair=").any { it in "+/=" })
        org.junit.Assert.assertEquals("Mu4a7yuiMp" to pub, com.example.floodrescue.ui.user.parseFamilyQr(link))
        org.junit.Assert.assertEquals("a" to "b", com.example.floodrescue.ui.user.parseFamilyQr("a|b"))
        org.junit.Assert.assertNull(com.example.floodrescue.ui.user.parseFamilyQr("https://x.web.app/#pair=bad"))
    }

    @Test fun autoSendSeconds_clampTo3to60_default60() {
        assertEquals(60, com.example.floodrescue.data.store.clampAutoSend(null))
        assertEquals(3, com.example.floodrescue.data.store.clampAutoSend(1))
        assertEquals(60, com.example.floodrescue.data.store.clampAutoSend(99))
        assertEquals(15, com.example.floodrescue.data.store.clampAutoSend(15))
    }
}
