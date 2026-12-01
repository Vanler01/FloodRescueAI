package com.example.floodrescue.data.backend

import com.example.floodrescue.data.Envelope
import com.example.floodrescue.data.Feedback
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.data.crypto.Sealed
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.ConsentReceipt
import kotlinx.coroutines.flow.Flow

enum class BackendMode(val labelTh: String) { DEMO("โหมดเดโม (เครื่องเดียว)"), FIREBASE("Firebase (ใช้งานจริง)") }

/**
 * "ตู้ไปรษณีย์" — เห็นแต่ซองเข้ารหัส + ช่องพื้นที่หยาบ
 * ผังข้อมูลเดียวกับ plan.md §4.3 (RTDB) · DemoBackend ทำแบบเดียวกันในเครื่อง
 */
interface Backend {
    val mode: BackendMode

    /** ผู้ช่วยเหลือที่รายงานตัวใน 9 ช่องรอบ cell ภายใน 30 นาที (สูงสุด 30 คน) */
    suspend fun findRescuers(cell: String): List<RecipientKey>
    suspend fun publishIncident(env: Envelope, familyKeyIds: List<String>)
    /** เพิ่มกุญแจผู้รับใหม่ให้เคสที่ส่งไปแล้ว (P15: ผู้ช่วยเหลือเข้ามาทีหลัง) */
    suspend fun addRecipients(cell: String, incidentId: String, wrapped: Map<String, String>)
    /** known = ซองที่ผู้เรียกมีอยู่แล้ว (เจ้าของเคสอ่าน /incidents ไม่ได้ตามกฎ จึงต้องส่งมาเอง) */
    suspend fun closeIncident(cell: String, incidentId: String, keepForArchive: Boolean, known: Envelope? = null)
    /** เคสยังไม่จบ → เลื่อนเวลาหมดอายุออกไป (เจ้าของเคสเรียก) · กฎยอมได้ไม่เกิน now + 25 ชม. */
    suspend fun extendIncident(cell: String, incidentId: String, familyKeyIds: List<String>, expiresAt: Long)
    fun observeIncidents(cells: List<String>): Flow<List<Envelope>>

    suspend fun setRescuerPresence(cell: String, key: RecipientKey, online: Boolean)
    /** v0.3.0 ข้อ k: role = "coordinator" สำหรับผู้ประสานงาน (ทะเบียนเดียวกับผู้ช่วยเหลือ) */
    suspend fun setPresence(cell: String, key: RecipientKey, online: Boolean, role: String?) = setRescuerPresence(cell, key, online)

    // ---------- v0.3.0 ข้อ e: ตำแหน่งผู้ช่วยเหลือระหว่างเดินทาง (ซองเข้ารหัสถึง payload.reply) ----------
    suspend fun postTrack(incidentId: String, sealed: Sealed) {}
    fun observeTrack(incidentId: String): Flow<Sealed?> = kotlinx.coroutines.flow.flowOf(null)
    suspend fun clearTrack(incidentId: String) {}
    // ---------- v0.3.0 ข้อ k: มอบเคส / รวมเคสซ้ำ ----------
    suspend fun setAssign(incidentId: String, a: Assign) {}
    fun observeAssign(): Flow<Map<String, Assign>> = kotlinx.coroutines.flow.flowOf(emptyMap())
    /** ทะเบียนผู้ช่วยเหลือ/ผู้ประสานงานใน 9 ช่อง (ไม่มี uid/pub) */
    suspend fun rescuerCounts(cell: String): List<PresenceInfo> = emptyList()

    suspend fun postStatus(incidentId: String, sealed: Sealed)
    fun observeStatus(incidentId: String): Flow<List<Sealed>>
    /** ลบซองสถานะของเคส — เรียกเมื่อผู้ขอความช่วยเหลือปิดเคสแล้ว (ปิดเคสฝั่งผู้ช่วยเหลือไม่ลบ เพื่อให้สถานะไปถึงผู้ใช้ก่อน) */
    suspend fun clearStatus(incidentId: String)
    /**
     * v0.3.0 (ข้อ a/d): ผู้ใช้ปิดเคส → ไม่ลบสถานะทันที ครอบครัวยังเห็น "จบแล้ว" อีก 24 ชม.
     * เขียน status/{id}/_meta {owner, closedAt?, expiresAt} — กฎ: ลบได้เฉพาะเจ้าของ/ผู้ช่วยเหลือ allowlist/หลังหมดอายุ
     * closedAt = null → แค่จองความเป็นเจ้าของ (เรียกหลังส่งเคสสำเร็จ ไม่อยู่ในเส้นทางส่ง)
     */
    suspend fun markStatus(incidentId: String, familyKeyIds: List<String>, closedAt: Long?, expiresAt: Long)

    fun observeFamilyInbox(familyKeyId: String): Flow<List<Envelope>>

    suspend fun archivePublicKey(): RecipientKey?
    suspend fun submitFeedback(fb: Feedback): Boolean
    suspend fun submitConsentReceipt(installId: String, receipt: ConsentReceipt): Boolean
    suspend fun fetchAppConfig(): AppConfig?

    // ---------- v0.3.0 สถิติออนไลน์แบบไม่ระบุตัวตน (/online/{sid}) — ล้มเหลวเงียบ ๆ ไม่กระทบ SOS ----------
    /** แอปอยู่หน้าจอ: เขียน {p,v,l,t} เมื่อต่อเซิร์ฟเวอร์ติด + onDisconnect ลบเอง */
    fun startPresence(version: String, lang: String) {}
    /** มีพิกัดอยู่แล้วเท่านั้น (ไม่ขอสิทธิ์เพิ่ม) · zone = geohash 3 ตัว */
    fun updatePresenceZone(zone: String) {}
    fun stopPresence() {}
}

/** ข้อมูลที่ขึ้นเซิร์ฟเวอร์เป็นสถิติออนไลน์ — มีเท่านี้: p,v,l,z?,t · ไม่มี uid/IP/device id/พิกัดละเอียด */
object OnlinePayload {
    /** 20 ตัวฐานสิบหก สุ่มด้วย SecureRandom ใหม่ทุกครั้งที่เปิดแอป ไม่เก็บลงเครื่อง */
    fun newSid(random: java.security.SecureRandom = java.security.SecureRandom()): String {
        val b = ByteArray(10); random.nextBytes(b)
        return b.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
    fun build(version: String, lang: String, zone: String?, t: Any): Map<String, Any> {
        val o = linkedMapOf<String, Any>("p" to "android", "v" to version.take(20), "l" to lang.take(8))
        val z = zone?.take(3)
        if (z != null && Regex("^[0-9b-hjkmnp-z]{3}$").matches(z)) o["z"] = z
        o["t"] = t
        return o
    }
}

/** ข้อ k: by = keyId ผู้ประสานงาน · dupOf = รหัสเคสหลักเมื่อรวมเคสซ้ำ · sealed = {rescuerKeyId, note} ถึงผู้ช่วยเหลือที่มอบ + กุญแจเคส */
data class Assign(val by: String, val at: Long = 0, val dupOf: String? = null, val sealed: Sealed? = null)
data class PresenceInfo(val cell: String, val keyId: String, val role: String, val seenAt: Long)

