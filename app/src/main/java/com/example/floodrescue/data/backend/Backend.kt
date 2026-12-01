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
}
