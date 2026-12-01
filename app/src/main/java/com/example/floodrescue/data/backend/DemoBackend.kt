package com.example.floodrescue.data.backend

import com.example.floodrescue.data.ARCHIVE_KEY_ID
import com.example.floodrescue.data.Envelope
import com.example.floodrescue.data.Feedback
import com.example.floodrescue.data.crypto.CryptoBox
import com.example.floodrescue.data.crypto.Identity
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.data.crypto.Sealed
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.ConsentReceipt
import com.example.floodrescue.domain.Geohash
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * โหมดเดโม: "เซิร์ฟเวอร์" อยู่ในหน่วยความจำของเครื่องนี้
 * ส่งจากโหมดผู้ใช้ → เห็นในโหมดผู้ช่วยเหลือของเครื่องเดียวกัน · ปิดแอป = หายหมด (ใช้ครั้งเดียวจริง)
 */
class DemoBackend(
    private val versionCode: Int,
    private val clock: () -> Long = System::currentTimeMillis,
) : Backend {
    override val mode = BackendMode.DEMO

    private data class Presence(val key: RecipientKey, val seenAt: Long)
    private data class Db(
        val incidents: Map<String, Envelope> = emptyMap(),          // id → ซอง
        val family: Map<String, Set<String>> = emptyMap(),           // familyKeyId → incident ids
        val rescuers: Map<String, Map<String, Presence>> = emptyMap(), // cell → keyId → presence
        val status: Map<String, List<Sealed>> = emptyMap(),
        val archive: Map<String, Envelope> = emptyMap(),
    )

    private val db = MutableStateFlow(Db())
    val feedbackLog = mutableListOf<Feedback>()
    val receiptLog = mutableListOf<Pair<String, ConsentReceipt>>()

    /** กุญแจคลังของเดโม (ในเครื่อง) — ใช้จริงอยู่ออฟไลน์ที่ผู้ถือกุญแจ */
    private val archiveIdentity by lazy { Identity(CryptoBox.newIdentity().handle, ARCHIVE_KEY_ID) }

    /** ค่าจำลองจาก server สำหรับทดสอบการอัปเดต (ตั้งได้จากหน้าตั้งค่าในโหมดเดโม) */
    var appConfig = AppConfig(
        latestVersionName = "0.2.1", latestVersionCode = versionCode, minSupportedVersionCode = 1,
        criticalVersionCode = 0, changelog = "เวอร์ชันแรกของแอป Android: 2 โหมด ผู้ใช้/ผู้ช่วยเหลือ",
    )

    override suspend fun findRescuers(cell: String): List<RecipientKey> {
        val now = clock(); val cells = Geohash.neighbors9(cell)
        return db.value.rescuers.filterKeys { it in cells }.values.flatMap { it.values }
            .filter { now - it.seenAt <= 30 * 60_000 }.sortedByDescending { it.seenAt }.take(30).map { it.key }
    }

    override suspend fun publishIncident(env: Envelope, familyKeyIds: List<String>) = db.update { d ->
        d.copy(incidents = d.incidents + (env.id to env),
            family = d.family + familyKeyIds.associateWith { (d.family[it] ?: emptySet()) + env.id })
    }

    override suspend fun addRecipients(cell: String, incidentId: String, wrapped: Map<String, String>) = db.update { d ->
        val e = d.incidents[incidentId] ?: return@update d
        d.copy(incidents = d.incidents + (incidentId to e.copy(sealed = e.sealed.copy(recipients = e.sealed.recipients + wrapped))))
    }

    override suspend fun extendIncident(cell: String, incidentId: String, familyKeyIds: List<String>, expiresAt: Long) = db.update { d ->
        val e = d.incidents[incidentId] ?: return@update d
        d.copy(incidents = d.incidents + (incidentId to e.copy(expiresAt = expiresAt)))
    }

    override suspend fun closeIncident(cell: String, incidentId: String, keepForArchive: Boolean, known: Envelope?) = db.update { d ->
        val e = d.incidents[incidentId] ?: return@update d
        // ทำแบบเดียวกับ cron: โหมดเก็บบันทึก → ย้ายเข้าคลังโดยเหลือแค่กุญแจคลัง แล้วลบ
        val archive = if (keepForArchive && e.hasArchive)
            d.archive + (incidentId to e.copy(sealed = e.sealed.copy(recipients = mapOf(ARCHIVE_KEY_ID to e.sealed.recipients.getValue(ARCHIVE_KEY_ID)))))
        else d.archive
        d.copy(incidents = d.incidents - incidentId,
            family = d.family.mapValues { it.value - incidentId }, archive = archive)
    }

    override fun observeIncidents(cells: List<String>): Flow<List<Envelope>> = db.map { d ->
        val now = clock()
        d.incidents.values.filter { it.cell in cells && !it.closed }.sortedByDescending { it.createdAt }
    }

    override suspend fun setRescuerPresence(cell: String, key: RecipientKey, online: Boolean) = db.update { d ->
        val cur = d.rescuers[cell] ?: emptyMap()
        val next = if (online) cur + (key.keyId to Presence(key, clock())) else cur - key.keyId
        d.copy(rescuers = (d.rescuers + (cell to next)).filterValues { it.isNotEmpty() })
    }

    override suspend fun postStatus(incidentId: String, sealed: Sealed) = db.update { d ->
        d.copy(status = d.status + (incidentId to (d.status[incidentId].orEmpty() + sealed)))
    }

    override fun observeStatus(incidentId: String): Flow<List<Sealed>> = db.map { it.status[incidentId].orEmpty() }

    override suspend fun markStatus(incidentId: String, familyKeyIds: List<String>, closedAt: Long?, expiresAt: Long) = Unit   // โหมดเดโม: ไม่มีกฎสิทธิ์ให้ป้องกัน

    override suspend fun clearStatus(incidentId: String) = db.update { it.copy(status = it.status - incidentId) }

    override fun observeFamilyInbox(familyKeyId: String): Flow<List<Envelope>> = db.map { d ->
        d.family[familyKeyId].orEmpty().mapNotNull { d.incidents[it] }
    }

    override suspend fun archivePublicKey() = archiveIdentity.publicKey
    override suspend fun submitFeedback(fb: Feedback): Boolean { feedbackLog += fb; return true }
    override suspend fun submitConsentReceipt(installId: String, receipt: ConsentReceipt): Boolean { receiptLog += installId to receipt; return true }
    override suspend fun fetchAppConfig() = appConfig
    // สถิติออนไลน์: โหมดเดโมไม่ส่งอะไรออกจากเครื่อง
    override fun startPresence(version: String, lang: String) {}
    override fun updatePresenceZone(zone: String) {}
    override fun stopPresence() {}

    /** สำหรับ test/หน้าเดโม */
    fun archivedIds(): Set<String> = db.value.archive.keys
    fun archived(id: String): Envelope? = db.value.archive[id]
    fun openArchived(id: String): ByteArray? = db.value.archive[id]?.let { CryptoBox.open(it.sealed, archiveIdentity) }
}
