package com.example.floodrescue.data

import com.example.floodrescue.data.backend.Backend
import com.example.floodrescue.data.crypto.CryptoBox
import com.example.floodrescue.data.crypto.Identity
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.domain.Geohash
import com.example.floodrescue.domain.IncidentDraft
import com.example.floodrescue.domain.TriageResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.json.JSONObject
import java.util.UUID

const val CASE_TTL_MS = 24 * 3600_000L

// ======================= ฝั่งผู้ใช้ =======================

/** เคสที่กำลังเปิดอยู่ (อยู่ในหน่วยความจำเท่านั้น: กุญแจเคส + DEK ทิ้งเมื่อเคสจบ) */
class ActiveCase internal constructor(
    val id: String,
    val cell: String,
    val createdAt: Long,
    val payload: IncidentPayload,
    internal val caseKey: Identity,
    internal val dek: ByteArray,
    val recipientIds: Set<String>,
    val rescuerCount: Int,
    val familyCount: Int,
    val archived: Boolean,
)

class IncidentService(private val backend: Backend, private val clock: () -> Long = System::currentTimeMillis) {
    private val _active = MutableStateFlow<ActiveCase?>(null)
    val active: StateFlow<ActiveCase?> = _active.asStateFlow()

    /**
     * ส่งคำขอ: แนบพิกัดหลัง AI ทำงานเสร็จ (AI ไม่เห็นพิกัด) → เข้ารหัส HPKE แยกผู้รับ → ส่ง
     * @param lat/lng null = ไม่มี GPS (ใช้ coarseCell แทน ถ้ามี)
     */
    suspend fun send(
        draft: IncidentDraft, triage: TriageResult, lat: Double?, lng: Double?, coarseCell: String?,
        profileShare: Map<String, String>, note: String, keepArchive: Boolean, family: List<RecipientKey>,
    ): ActiveCase {
        val cell = when {
            lat != null && lng != null -> Geohash.encode(lat, lng, 5)
            coarseCell != null -> coarseCell
            else -> ""
        }
        val approx = if (cell.isNotEmpty()) Geohash.decode(cell) else null
        val caseKey = CryptoBox.newIdentity()
        val rescuers = if (cell.isNotEmpty()) runCatching { backend.findRescuers(cell) }.getOrDefault(emptyList()) else emptyList()
        val archiveKey = if (keepArchive) runCatching { backend.archivePublicKey() }.getOrNull() else null
        val now = clock()
        val reply = listOf(caseKey.publicKey) + family + listOfNotNull(archiveKey)
        val payload = triage.toPayload(draft, lat, lng, approx?.lat ?: 0.0, approx?.lng ?: 0.0, profileShare, note, now, reply)
        val recipients = (rescuers + family + listOfNotNull(archiveKey)).distinctBy { it.keyId }
        val dek = CryptoBox.newDek()
        val sealed = CryptoBox.sealWithDek(Json.payload(payload).toString().toByteArray(), dek, recipients)
        val id = "c" + UUID.randomUUID().toString().replace("-", "").take(10)
        val env = Envelope(id, cell, now, now + CASE_TTL_MS, caseKey.publicKey, sealed)
        backend.publishIncident(env, family.map { it.keyId })
        val c = ActiveCase(id, cell, now, payload, caseKey, dek, recipients.map { it.keyId }.toSet(),
            rescuers.size, family.size, archiveKey != null)
        _active.value = c
        return c
    }

    /** P15: หาผู้ช่วยเหลือที่เข้ามาใหม่แล้วห่อ DEK เพิ่ม (เรียกทุก 1 นาทีขณะเคสเปิด) · คืนจำนวนที่เพิ่ม */
    suspend fun refreshRecipients(): Int {
        val c = _active.value ?: return 0
        if (c.cell.isEmpty()) return 0
        val fresh = backend.findRescuers(c.cell).filter { it.keyId !in c.recipientIds }
        if (fresh.isEmpty()) return 0
        backend.addRecipients(c.cell, c.id, fresh.associate { it.keyId to CryptoBox.wrapFor(c.dek, it) })
        _active.value = ActiveCase(c.id, c.cell, c.createdAt, c.payload, c.caseKey, c.dek,
            c.recipientIds + fresh.map { it.keyId }, c.rescuerCount + fresh.size, c.familyCount, c.archived)
        return fresh.size
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun statuses(): Flow<List<StatusUpdate>> = _active.flatMapLatest { c ->
        if (c == null) flowOf(emptyList())
        else backend.observeStatus(c.id).map { list ->
            list.mapNotNull { s -> CryptoBox.open(s, c.caseKey)?.let { Json.status(JSONObject(String(it))) } }
        }
    }

    suspend fun cancel() {
        val c = _active.value ?: return
        backend.postStatus(c.id, CryptoBox.seal(Json.status(StatusUpdate(CaseStatus.CANCELLED, clock(), "user")).toString().toByteArray(), c.payload.reply))
        backend.closeIncident(c.cell, c.id, keepForArchive = c.archived)
        finish()
    }

    /** เคสจบ: ทิ้งกุญแจเคสและ DEK */
    fun finish() {
        _active.value?.dek?.fill(0)
        _active.value = null
    }
}

// ======================= ฝั่งผู้ช่วยเหลือ =======================

data class RescuerCase(val envelope: Envelope, val payload: IncidentPayload, val myStatus: CaseStatus)

class RescuerService(
    private val backend: Backend,
    private val me: Identity,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _cell = MutableStateFlow<String?>(null)
    val onlineCell: StateFlow<String?> = _cell.asStateFlow()
    private val myStatus = MutableStateFlow<Map<String, CaseStatus>>(emptyMap())
    val keyId get() = me.publicKey.keyId

    suspend fun goOnline(lat: Double, lng: Double) {
        val cell = Geohash.encode(lat, lng, 5)
        _cell.value?.let { if (it != cell) backend.setRescuerPresence(it, me.publicKey, false) }
        backend.setRescuerPresence(cell, me.publicKey, true)
        _cell.value = cell
    }

    /** รายงานตัวซ้ำทุก 15 นาทีขณะออนไลน์ */
    suspend fun heartbeat() { _cell.value?.let { backend.setRescuerPresence(it, me.publicKey, true) } }

    suspend fun goOffline() {
        _cell.value?.let { backend.setRescuerPresence(it, me.publicKey, false) }
        _cell.value = null
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun cases(): Flow<List<RescuerCase>> = _cell.flatMapLatest { cell ->
        if (cell == null) flowOf(emptyList())
        else combine(backend.observeIncidents(Geohash.neighbors9(cell)), myStatus) { envs, st ->
            envs.mapNotNull { e ->
                val pt = CryptoBox.open(e.sealed, me) ?: return@mapNotNull null
                RescuerCase(e, Json.payload(JSONObject(String(pt))), st[e.id] ?: CaseStatus.SENT)
            }.sortedByDescending { it.payload.score }
        }
    }

    /** ส่งสถานะ (เข้ารหัสถึงกุญแจเคส + ครอบครัว + คลัง) · RESCUED = ปิดเคส */
    suspend fun updateStatus(case: RescuerCase, status: CaseStatus, note: String = "") {
        val su = StatusUpdate(status, clock(), keyId, note)
        backend.postStatus(case.envelope.id, CryptoBox.seal(Json.status(su).toString().toByteArray(), case.payload.reply))
        myStatus.value = myStatus.value + (case.envelope.id to status)
        if (status == CaseStatus.RESCUED) {
            backend.closeIncident(case.envelope.cell, case.envelope.id, keepForArchive = case.envelope.hasArchive)
            myStatus.value = myStatus.value - case.envelope.id   // ลบข้อมูลเคสออกจากเครื่อง
        }
    }
}

// ======================= ฝั่งครอบครัว =======================

data class FamilyAlert(val envelope: Envelope, val payload: IncidentPayload, val statuses: List<StatusUpdate>)

class FamilyService(private val backend: Backend, private val me: Identity) {
    val myKey: RecipientKey get() = me.publicKey

    @OptIn(ExperimentalCoroutinesApi::class)
    fun inbox(): Flow<List<FamilyAlert>> = backend.observeFamilyInbox(me.publicKey.keyId).flatMapLatest { envs ->
        if (envs.isEmpty()) return@flatMapLatest flowOf(emptyList())
        val flows = envs.mapNotNull { e ->
            val pt = CryptoBox.open(e.sealed, me) ?: return@mapNotNull null
            val p = Json.payload(JSONObject(String(pt)))
            backend.observeStatus(e.id).map { list ->
                FamilyAlert(e, p, list.mapNotNull { s -> CryptoBox.open(s, me)?.let { Json.status(JSONObject(String(it))) } })
            }
        }
        if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { it.toList().sortedByDescending { a -> a.payload.createdAt } }
    }
}

