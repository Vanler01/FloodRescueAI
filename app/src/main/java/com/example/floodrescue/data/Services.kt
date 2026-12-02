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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.UUID

const val CASE_TTL_MS = 24 * 3600_000L
/** เหลือเวลาน้อยกว่านี้ → ต่ออายุเคสที่ยังไม่จบ */
const val EXTEND_WHEN_LEFT_MS = 12 * 3600_000L

// ======================= ฝั่งผู้ใช้ =======================

/** เคสที่กำลังเปิดอยู่: กุญแจเคส + DEK อยู่ในหน่วยความจำ และสำรองแบบเข้ารหัสในเครื่อง (กันแอปถูกปิดกลางเคส — H5) */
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
    internal val envelope: Envelope,
) {
    internal fun copyWith(recipientIds: Set<String>, rescuerCount: Int, envelope: Envelope) =
        ActiveCase(id, cell, createdAt, payload, caseKey, dek, recipientIds, rescuerCount, familyCount, archived, envelope)
}

/** ที่เก็บเคสที่เปิดอยู่ (Android: เข้ารหัสด้วย Keystore · test: ในหน่วยความจำ) */
interface CaseStore {
    suspend fun save(json: String, caseKey: Identity)
    suspend fun load(): Pair<String, Identity>?
    suspend fun clear()
}

class IncidentService(
    private val backend: Backend,
    private val clock: () -> Long = System::currentTimeMillis,
    private val scope: kotlinx.coroutines.CoroutineScope? = null,
    private val store: CaseStore? = null,
) {
    private val _active = MutableStateFlow<ActiveCase?>(null)
    /** สถานะที่เคยได้รับแล้ว (กันหายถ้าซองบน server ถูกลบ) */
    private val seen = MutableStateFlow<List<StatusUpdate>>(emptyList())
    val active: StateFlow<ActiveCase?> = _active.asStateFlow()
    private val sendLock = kotlinx.coroutines.sync.Mutex()

    /**
     * ส่งคำขอ: แนบพิกัดหลัง AI ทำงานเสร็จ (AI ไม่เห็นพิกัด) → เข้ารหัส HPKE แยกผู้รับ → ส่ง
     * @param lat/lng null = ไม่มี GPS (ใช้ coarseCell แทน ถ้ามี) · ไม่มีทั้งคู่ = ส่งได้แค่ครอบครัวในแอป
     * กดส่งซ้ำระหว่างกำลังส่ง = คืนเคสเดิม ไม่สร้างเคสซ้ำ (M2)
     */
    suspend fun send(
        draft: IncidentDraft, triage: TriageResult, lat: Double?, lng: Double?, coarseCell: String?,
        profileShare: Map<String, String>, note: String, keepArchive: Boolean, family: List<RecipientKey>,
    ): ActiveCase = sendLock.withLock {
        _active.value?.let { if (clock() - it.createdAt < 10_000) return@withLock it }
        val cell = when {
            lat != null && lng != null -> Geohash.encode(lat, lng, 5)
            coarseCell != null -> coarseCell
            else -> ""
        }
        val approx = if (cell.isNotEmpty()) Geohash.decode(cell) else null
        val caseKey = CryptoBox.newIdentity()
        val rescuers = if (cell.isNotEmpty()) runCatching { backend.findRescuers(cell) }.getOrDefault(emptyList()) else emptyList()
        val archiveKey = if (keepArchive) runCatching { backend.archivePublicKey() }.getOrNull() else null
        val goodFamily = family.filter { CryptoBox.isValidKey(it) }
        val now = clock()
        val reply = listOf(caseKey.publicKey) + goodFamily + listOfNotNull(archiveKey)
        val payload = triage.toPayload(draft, lat, lng, approx?.lat ?: 0.0, approx?.lng ?: 0.0, profileShare, note, now, reply)
        val recipients = (rescuers + goodFamily + listOfNotNull(archiveKey)).distinctBy { it.keyId }
        val dek = CryptoBox.newDek()
        val sealed = CryptoBox.sealWithDek(Json.payload(payload).toString().toByteArray(), dek, recipients)
        val id = "c" + UUID.randomUUID().toString().replace("-", "").take(10)
        val env = Envelope(id, cell, now, now + CASE_TTL_MS, caseKey.publicKey, sealed)
        if (cell.isEmpty() && goodFamily.isEmpty()) throw NoDestinationException()
        backend.publishIncident(env, goodFamily.map { it.keyId })
        val c = ActiveCase(id, cell, now, payload, caseKey, dek, sealed.recipients.keys, rescuers.size, goodFamily.size, archiveKey != null, env)
        _active.value = c
        persist(c)
        c
    }

    /** P15: หาผู้ช่วยเหลือที่เข้ามาใหม่แล้วห่อ DEK เพิ่ม (เรียกทุก 1 นาทีขณะเคสเปิด) · คืนจำนวนที่เพิ่ม */
    suspend fun refreshRecipients(): Int {
        val c = _active.value ?: return 0
        if (c.cell.isEmpty()) return 0
        val fresh = backend.findRescuers(c.cell).filter { it.keyId !in c.recipientIds }
        if (fresh.isEmpty()) return 0
        val wrapped = fresh.mapNotNull { r -> runCatching { r.keyId to CryptoBox.wrapFor(c.dek, r) }.getOrNull() }.toMap()
        if (wrapped.isEmpty()) return 0
        backend.addRecipients(c.cell, c.id, wrapped)
        val env = c.envelope.copy(sealed = c.envelope.sealed.copy(recipients = c.envelope.sealed.recipients + wrapped))
        val n = c.copyWith(c.recipientIds + wrapped.keys, c.rescuerCount + wrapped.size, env)
        _active.value = n
        persist(n)
        return wrapped.size
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun statuses(): Flow<List<StatusUpdate>> = _active.flatMapLatest { c ->
        if (c == null) flowOf(emptyList())
        else backend.observeStatus(c.id).map { list ->
            val fresh = list.mapNotNull { s -> runCatching { CryptoBox.open(s, c.caseKey)?.let { Json.status(JSONObject(String(it))) } }.getOrNull() }
            val merged = (seen.value + fresh).distinctBy { it.status to it.at }.sortedBy { it.at }
            seen.value = merged
            merged
        }
    }

    /** v0.3.0 ข้อ e: ตำแหน่งผู้ช่วยเหลือ ถอดด้วยกุญแจเคส · null = ไม่มี/ถอดไม่ได้ */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun track(): Flow<TrackPos?> = _active.flatMapLatest { c ->
        if (c == null) flowOf(null) else backend.observeTrack(c.id).map { s -> s?.let { openTrack(it, c.caseKey) } }
    }

    /** ยกเลิกเคส: ไม่ว่าเน็ตจะล่มหรือไม่ กุญแจในเครื่องถูกทิ้งเสมอ · คืน false ถ้าแจ้ง server ไม่สำเร็จ */
    suspend fun cancel(): Boolean {
        val c = _active.value ?: return true
        val ok = runCatching {
            backend.postStatus(c.id, CryptoBox.seal(Json.status(StatusUpdate(CaseStatus.CANCELLED, clock(), "user")).toString().toByteArray(), c.payload.reply))
            backend.closeIncident(c.cell, c.id, keepForArchive = c.archived, known = c.envelope)
        }.isSuccess
        finish()
        return ok
    }

    /** ครอบครัวที่ได้รับเคสนี้ (ไม่รวมกุญแจเคสและคลัง) */
    private fun familyIds(c: ActiveCase) = c.payload.reply.map { it.keyId }.filter { it != c.envelope.casePub.keyId && it != ARCHIVE_KEY_ID }

    /**
     * เคสจบ: ทิ้งกุญแจเคส DEK และสำเนาในเครื่อง · v0.3.0: ซองสถานะ **ไม่ลบทันที** — ครอบครัวเห็นสถานะสุดท้ายอีก 24 ชม.
     * (ติดป้าย _meta ให้หมดอายุ แล้วตัวลบตามเวลา/เครื่องครอบครัวลบภายหลัง)
     */
    fun finish() {
        val c = _active.value ?: return
        val now = clock()
        scope?.launch { runCatching { backend.markStatus(c.id, familyIds(c), now, now + CASE_TTL_MS) }; runCatching { store?.clear() } }
        c.dek.fill(0)
        seen.value = emptyList()
        _active.value = null
    }

    /** เปิดแอปใหม่: กู้เคสที่ยังไม่จบ · เคสที่ยังไม่จบไม่หมดอายุ (ต่ออายุให้ทันทีถ้าใกล้/เลยเวลา) */
    suspend fun restore() {
        if (_active.value != null) return
        val (json, key) = runCatching { store?.load() }.getOrNull() ?: return
        val c = runCatching {
            val o = JSONObject(json)
            val env = Json.envelope(o.getJSONObject("env"))
            run {
                val rec = o.getJSONArray("recipientIds")
                ActiveCase(env.id, env.cell, env.createdAt, Json.payload(o.getJSONObject("payload")), key,
                    CryptoBox.unb64(o.getString("dek")), List(rec.length()) { rec.getString(it) }.toSet(),
                    o.getInt("rescuerCount"), o.getInt("familyCount"), o.getBoolean("archived"), env)
            }
        }.getOrNull()
        if (c == null) runCatching { store?.clear() } else { _active.value = c; runCatching { extendIfNeeded() }; scope?.launch { runCatching { refreshRecipients() } } }   // ไม่รอ: Splash ต้องไม่ค้างตอนไม่มีเน็ต
    }

    /**
     * เคสยังไม่จบ = ยังต้องการความช่วยเหลือ → ต่ออายุอีก 24 ชม. เมื่อเหลือน้อยกว่า 12 ชม. (เรียกทุกนาทีจากหน้าสถานะ)
     * ช่วยสำเร็จ/ยกเลิก → ซองถูกลบทันที · ซองสถานะลบเมื่อผู้ใช้ปิดเคส · คืน true ถ้าต่ออายุ
     */
    suspend fun extendIfNeeded(): Boolean {
        val c = _active.value ?: return false
        val now = clock()
        if (c.envelope.expiresAt - now > EXTEND_WHEN_LEFT_MS) return false
        val exp = now + CASE_TTL_MS
        backend.extendIncident(c.cell, c.id, familyIds(c), exp)
        val n = c.copyWith(c.recipientIds, c.rescuerCount, c.envelope.copy(expiresAt = exp))
        _active.value = n
        persist(n)
        return true
    }

    private suspend fun persist(c: ActiveCase) {
        val o = JSONObject().put("env", Json.envelope(c.envelope)).put("payload", Json.payload(c.payload))
            .put("dek", CryptoBox.b64(c.dek)).put("recipientIds", org.json.JSONArray(c.recipientIds.toList()))
            .put("rescuerCount", c.rescuerCount).put("familyCount", c.familyCount).put("archived", c.archived)
        runCatching { store?.save(o.toString(), c.caseKey) }
    }
}

/** ไม่มีตำแหน่ง และไม่มีครอบครัวที่จับคู่ในแอป = ส่งไม่ถึงใคร → หน้าจอต้องให้โทร 1669 / ส่ง SMS */
class NoDestinationException : Exception("no location and no paired family")

// ======================= ฝั่งผู้ช่วยเหลือ =======================

data class RescuerCase(val envelope: Envelope, val payload: IncidentPayload, val myStatus: CaseStatus)

class RescuerService(
    private val backend: Backend,
    private val me: Identity,
    private val clock: () -> Long = System::currentTimeMillis,
    private val scope: kotlinx.coroutines.CoroutineScope? = null,
) {
    private var beat: kotlinx.coroutines.Job? = null
    private var share: kotlinx.coroutines.Job? = null
    private val _cell = MutableStateFlow<String?>(null)
    val onlineCell: StateFlow<String?> = _cell.asStateFlow()
    private val myStatus = MutableStateFlow<Map<String, CaseStatus>>(emptyMap())
    val keyId get() = me.publicKey.keyId

    suspend fun goOnline(lat: Double, lng: Double) {
        val cell = Geohash.encode(lat, lng, 5)
        _cell.value?.let { if (it != cell) backend.setRescuerPresence(it, me.publicKey, false) }
        backend.setRescuerPresence(cell, me.publicKey, true)
        _cell.value = cell
        // รายงานตัวทุก 15 นาทีขณะออนไลน์ ไม่ว่าจะอยู่หน้าไหน (H6)
        beat?.cancel()
        beat = scope?.launch { while (true) { kotlinx.coroutines.delay(15 * 60_000L); runCatching { heartbeat() } } }
        // finding บอทรอบ 1 ข้อ 1: ห่อกุญแจต่อให้ผู้ช่วยเหลือที่เพิ่งออนไลน์ทุก ~1 นาที (สุ่มเวลาเล็กน้อย กันทุกเครื่องเขียนพร้อมกัน)
        share?.cancel()
        share = scope?.launch {
            while (true) {
                kotlinx.coroutines.delay(60_000L + kotlin.random.Random.nextLong(15_000L))
                val c = _cell.value ?: continue
                runCatching { shareWithNewRescuers(backend.observeIncidents(Geohash.neighbors9(c)).first()) }
            }
        }
    }

    /**
     * finding บอทรอบ 1 ข้อ 1: เดิมมีแค่เครื่องผู้ส่ง (ตอนเปิดหน้าสถานะค้าง) ที่ห่อ DEK ให้ผู้ช่วยเหลือคนใหม่
     * → ผู้ส่งปิดแอป = คนที่มาทีหลังไม่เห็นเคส · ตอนนี้ผู้ช่วยเหลือที่ถอดเคสได้อยู่แล้วห่อต่อให้ด้วย
     * ผู้รับมาจาก `/rescuers` ซึ่งเขียนได้เฉพาะคนใน allowlist (กฎเดิม) · ข้ามเคสหมดอายุ/ไม่มีโซน · คืนจำนวนกุญแจที่เพิ่ม
     */
    suspend fun shareWithNewRescuers(envs: List<Envelope>): Int {
        var added = 0
        val byCell = HashMap<String, List<RecipientKey>>()
        val now = clock()
        for (e in envs) {
            if (e.cell.isEmpty() || e.expiresAt < now) continue
            val fresh = byCell.getOrPut(e.cell) { runCatching { backend.findRescuers(e.cell) }.getOrDefault(emptyList()) }
                .filter { it.keyId !in e.sealed.recipients && CryptoBox.isValidKey(it) }
            if (fresh.isEmpty()) continue
            val dek = CryptoBox.unwrapDek(e.sealed, me) ?: continue
            try {
                val wrapped = fresh.mapNotNull { r -> runCatching { r.keyId to CryptoBox.wrapFor(dek, r) }.getOrNull() }.toMap()
                if (wrapped.isNotEmpty() && runCatching { backend.addRecipients(e.cell, e.id, wrapped) }.isSuccess) added += wrapped.size
            } finally { dek.fill(0) }
        }
        return added
    }

    /** รายงานตัวซ้ำทุก 15 นาทีขณะออนไลน์ */
    suspend fun heartbeat() { _cell.value?.let { backend.setRescuerPresence(it, me.publicKey, true) } }

    suspend fun goOffline() {
        beat?.cancel(); beat = null
        share?.cancel(); share = null
        val cell = _cell.value
        _cell.value = null   // หน้าจอเป็นออฟไลน์ทันที แม้ไม่มีเน็ต (onDisconnect ลบให้เมื่อหลุด)
        cell?.let { runCatching { backend.setRescuerPresence(it, me.publicKey, false) } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun cases(): Flow<List<RescuerCase>> = _cell.flatMapLatest { cell ->
        if (cell == null) flowOf(emptyList())
        else combine(backend.observeIncidents(Geohash.neighbors9(cell)), myStatus) { envs, st ->
            envs.mapNotNull { e ->
                // ซองที่ถอดไม่ได้หรือข้อมูลเสีย = ข้าม ไม่ให้แอปผู้ช่วยเหลือล่ม (H3)
                runCatching {
                    val pt = CryptoBox.open(e.sealed, me) ?: return@mapNotNull null
                    RescuerCase(e, Json.payload(JSONObject(String(pt))), st[e.id] ?: CaseStatus.SENT)
                }.getOrNull()
            }.sortedByDescending { it.payload.score }
        }
    }

    /** v0.3.0 ข้อ k: เคสซ้ำ (dupOf) ถูกซ่อน · mine = ซองมอบหมายเปิดได้ด้วยกุญแจของเรา และ rescuerKeyId ตรง */
    fun assignInfo(): Flow<Map<String, AssignInfo>> = backend.observeAssign().map { m ->
        m.mapValues { (_, a) ->
            val mine = a.sealed?.let { s ->
                runCatching { CryptoBox.open(s, me)?.let { JSONObject(String(it)).optString("rescuerKeyId") == keyId } }.getOrNull()
            } ?: false
            AssignInfo(dup = a.dupOf != null, mine = mine)
        }
    }

    /** v0.3.0 ข้อ e: ส่งตำแหน่งตัวเองแบบเข้ารหัสถึง payload.reply (ไม่รวมคลังถาวร) */
    suspend fun postTrack(case: RescuerCase, lat: Double, lng: Double) {
        val to = trackRecipients(case.payload.reply)
        if (to.isEmpty()) return
        val body = JSONObject().put("lat", lat).put("lng", lng).put("at", clock())
        backend.postTrack(case.envelope.id, CryptoBox.seal(body.toString().toByteArray(), to))
    }
    suspend fun clearTrack(incidentId: String) { runCatching { backend.clearTrack(incidentId) } }

    /** ส่งสถานะ (เข้ารหัสถึงกุญแจเคส + ครอบครัว + คลัง) · RESCUED = ปิดเคส */
    private val statusLock = kotlinx.coroutines.sync.Mutex()
    suspend fun updateStatus(case: RescuerCase, status: CaseStatus, note: String = "") = statusLock.withLock {
        if ((myStatus.value[case.envelope.id] ?: CaseStatus.SENT).ordinal >= status.ordinal) return@withLock   // กดซ้ำ (M2)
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

    /** v0.3.0 ข้อ e: ตำแหน่งผู้ช่วยเหลือของเคสที่ครอบครัวได้รับ (ถอดด้วยกุญแจครอบครัว) */
    fun track(incidentId: String): Flow<TrackPos?> = backend.observeTrack(incidentId).map { s -> s?.let { openTrack(it, me) } }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun inbox(): Flow<List<FamilyAlert>> = backend.observeFamilyInbox(me.publicKey.keyId).flatMapLatest { envs ->
        if (envs.isEmpty()) return@flatMapLatest flowOf(emptyList())
        val flows = envs.mapNotNull { e ->
            val p = runCatching { CryptoBox.open(e.sealed, me)?.let { Json.payload(JSONObject(String(it))) } }.getOrNull() ?: return@mapNotNull null
            backend.observeStatus(e.id).map { list ->
                FamilyAlert(e, p, list.mapNotNull { s -> runCatching { CryptoBox.open(s, me)?.let { Json.status(JSONObject(String(it))) } }.getOrNull() })
            }
        }
        if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { it.toList().sortedByDescending { a -> a.payload.createdAt } }
    }
}


// ======================= v0.3.0 ข้อ e/m: ติดตามผู้ช่วยเหลือ + ข้อความแชร์ (ฟังก์ชันล้วน ทดสอบได้) =======================

data class AssignInfo(val dup: Boolean, val mine: Boolean)

/** ตำแหน่งผู้ช่วยเหลือที่ถอดแล้ว · at = เวลาที่ผู้ช่วยเหลือวัดตำแหน่ง (ms) */
data class TrackPos(val lat: Double, val lng: Double, val at: Long)

/** คลังถาวรไม่ควรได้ตำแหน่งสด */
fun trackRecipients(reply: List<RecipientKey>): List<RecipientKey> = reply.filter { it.keyId != ARCHIVE_KEY_ID }

fun openTrack(s: com.example.floodrescue.data.crypto.Sealed, me: Identity): TrackPos? = runCatching {
    val o = JSONObject(String(CryptoBox.open(s, me) ?: return null))
    val lat = o.getDouble("lat"); val lng = o.getDouble("lng")
    if (lat.isNaN() || lng.isNaN()) null else TrackPos(lat, lng, o.optLong("at", 0L))
}.getOrNull()

const val TRACK_STALE_MS = 90_000L
const val TRACK_EVERY_MS = 20_000L

/** km/eta/progress = null ถ้าไม่รู้พิกัดเคสหรือไม่มีตำแหน่ง · staleMin = null ถ้ายังสด (≤ 90 วินาที) */
data class TrackView(val km: Double?, val eta: Int?, val progress: Double?, val staleMin: Int?, val firstKm: Double?)

object Tracking {
    fun view(pos: TrackPos?, meLat: Double?, meLng: Double?, firstKm: Double?, now: Long): TrackView {
        var km: Double? = null; var eta: Int? = null; var prog: Double? = null; var first = firstKm
        if (pos != null && meLat != null && meLng != null) {
            val k = com.example.floodrescue.domain.Eta.roadKm(pos.lat, pos.lng, meLat, meLng)
            first = firstKm ?: k
            km = k; eta = com.example.floodrescue.domain.Eta.etaMin(k); prog = com.example.floodrescue.domain.Eta.progress(first, k)
        }
        val stale = if (pos != null && pos.at > 0 && now - pos.at > TRACK_STALE_MS) maxOf(1, ((now - pos.at) / 60_000).toInt()) else null
        return TrackView(km, eta, prog, stale, first)
    }
    /** 4.2 → "4.2" · 12.7 → "13" (เหมือน fmtKm ของเว็บ) */
    fun fmtKm(km: Double): String = if (km < 10) String.format(java.util.Locale.US, "%.1f", km) else Math.round(km).toString()
}

object ShareMessage {
    /** ลำดับบรรทัดคงที่: intro, people, maps, footer (ข้ามที่ว่าง) — ตรงกับ buildShareText ของเว็บ */
    fun build(intro: String, people: String, mapsUrl: String, footer: String): String =
        listOf(intro, people, mapsUrl, footer).filter { it.isNotBlank() }.joinToString("\n")
    fun mapsUrl(lat: Double?, lng: Double?): String = if (lat == null || lng == null) "" else "https://maps.google.com/?q=$lat,$lng"
}
