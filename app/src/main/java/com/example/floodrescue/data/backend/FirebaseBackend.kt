package com.example.floodrescue.data.backend

import com.example.floodrescue.data.ARCHIVE_KEY_ID
import com.example.floodrescue.data.Envelope
import com.example.floodrescue.data.Feedback
import com.example.floodrescue.data.Json
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.data.crypto.Sealed
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.ConsentReceipt
import com.example.floodrescue.domain.Geohash
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Realtime Database จริง (ผังเดียวกับ plan.md §4.3 · กฎใน firebase/database.rules.json)
 * - ทุกการเขียนต้อง sign in แบบไม่ระบุตัวตน (Anonymous Auth)
 * - ตำแหน่งผู้ช่วยเหลือ: onDisconnect().removeValue() = หลุดเน็ตแล้วหายเอง
 * - v0.2.0: คลังบันทึกเขียนไป /archive (อ่านไม่ได้จากแอป) · ย้ายไป Firestore + cron ในงาน T14
 */
class FirebaseBackend(private val db: FirebaseDatabase, private val auth: FirebaseAuth) : Backend {
    override val mode = BackendMode.FIREBASE
    private val root: DatabaseReference get() = db.reference

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
    }

    /** การเขียนของ RTDB จะค้างตลอดถ้าไม่มีเน็ต → จำกัด 10 วิ แล้วโยน error ให้หน้าจอบอกผู้ใช้ (H2) */
    private suspend fun <T> Task<T>.awaitW(ms: Long = 10_000): T = kotlinx.coroutines.withTimeout(ms) { await() }

    private suspend fun uid(): String {
        auth.currentUser?.let { return it.uid }
        return auth.signInAnonymously().awaitW().user?.uid ?: error("sign-in failed")
    }

    // ---------- JSON <-> ค่าที่ Firebase เก็บได้ ----------
    private fun toFb(v: Any?): Any? = when (v) {
        is JSONObject -> v.keys().asSequence().associateWith { toFb(v.get(it)) }
        is JSONArray -> List(v.length()) { toFb(v.get(it)) }
        JSONObject.NULL -> null
        else -> v
    }
    private fun fromFb(v: Any?): Any? = when (v) {
        is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> o.put(k.toString(), fromFb(x)) } }
        is List<*> -> JSONArray(v.map { fromFb(it) })
        null -> JSONObject.NULL
        else -> v
    }
    private fun snapObj(s: DataSnapshot): JSONObject? = (s.value as? Map<*, *>)?.let { fromFb(it) as JSONObject }

    private fun listen(ref: DatabaseReference): Flow<DataSnapshot?> = callbackFlow {
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { trySend(s) }
            override fun onCancelled(e: DatabaseError) { trySend(null) }   // ไม่มีสิทธิ์/หลุด = ว่าง
        }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    // ---------- ผู้ช่วยเหลือ ----------
    override suspend fun findRescuers(cell: String): List<RecipientKey> {
        uid()
        val now = System.currentTimeMillis()
        // 9 ช่องพร้อมกัน (เดิมทีละช่อง = รอได้ถึง 54 วิ)
        val snaps = kotlinx.coroutines.coroutineScope {
            Geohash.neighbors9(cell).map { c -> async { withTimeoutOrNull(6000) { root.child("rescuers").child(c).get().await() } } }.map { it.await() }
        }
        val out = mutableListOf<Pair<RecipientKey, Long>>()
        for (snap in snaps.filterNotNull()) for (r in snap.children) {
            val o = snapObj(r) ?: continue
            val seen = o.optLong("seenAt")
            if (now - seen <= 30 * 60_000 && o.has("keyId") && o.has("pub")) out += RecipientKey(o.getString("keyId"), o.getString("pub")) to seen
        }
        return out.sortedByDescending { it.second }.map { it.first }.distinctBy { it.keyId }.take(30)
    }

    override suspend fun setRescuerPresence(cell: String, key: RecipientKey, online: Boolean) = setPresence(cell, key, online, null)

    override suspend fun setPresence(cell: String, key: RecipientKey, online: Boolean, role: String?) {
        val me = uid()
        val ref = root.child("rescuers").child(cell).child(key.keyId)
        if (online) {
            // โปรเจกต์ทดสอบที่เปิด /config/selfRegister: ลงทะเบียนเป็นผู้ช่วยเหลือเอง · ตัวจริง: กฎปฏิเสธ (ผู้ดูแลเพิ่ม allowlist เอง)
            runCatching { root.child("rescuerAllowlist").child(me).setValue(true).awaitW(6000) }
            ref.onDisconnect().removeValue()
            val m = mutableMapOf<String, Any>("keyId" to key.keyId, "pub" to key.pub, "uid" to me, "seenAt" to ServerValue.TIMESTAMP)
            if (role != null) m["role"] = role
            ref.setValue(m).awaitW()
        } else {
            runCatching { ref.removeValue().awaitW() }   // ไม่มีเน็ต: onDisconnect จะลบให้เองเมื่อหลุด
        }
    }

    // ---------- เคส ----------
    override suspend fun publishIncident(env: Envelope, familyKeyIds: List<String>) {
        val me = uid()
        val data = toFb(Json.envelope(env).put("owner", me))
        val updates = HashMap<String, Any?>()
        if (env.cell.isNotEmpty()) updates["incidents/${env.cell}/${env.id}"] = data   // ไม่มีตำแหน่ง = ส่งได้แค่ครอบครัว
        familyKeyIds.filter { k -> k.none { it in ".#$[]/" } }.forEach { updates["familyInbox/$it/${env.id}"] = data }
        if (updates.isEmpty()) error("no destination")
        // ข้อ d: จองความเป็นเจ้าของสถานะในการเขียนครั้งเดียวกัน (กันคนอื่นแย่งจอง _meta ก่อน)
        updates["status/${env.id}/_meta"] = hashMapOf<String, Any?>("owner" to me, "closedAt" to null, "expiresAt" to env.expiresAt)
        root.updateChildren(updates).awaitW()
    }

    override suspend fun addRecipients(cell: String, incidentId: String, wrapped: Map<String, String>) {
        uid()
        val updates = wrapped.mapKeys { "incidents/$cell/$incidentId/sealed/recipients/${it.key}" }
        root.updateChildren(updates).awaitW()
    }

    override suspend fun extendIncident(cell: String, incidentId: String, familyKeyIds: List<String>, expiresAt: Long) {
        uid()
        val updates = HashMap<String, Any?>()
        if (cell.isNotEmpty()) updates["incidents/$cell/$incidentId/expiresAt"] = expiresAt
        familyKeyIds.filter { k -> k.none { it in ".#$[]/" } }.forEach { updates["familyInbox/$it/$incidentId/expiresAt"] = expiresAt }
        if (updates.isNotEmpty()) root.updateChildren(updates).awaitW()
    }

    override suspend fun closeIncident(cell: String, incidentId: String, keepForArchive: Boolean, known: Envelope?) {
        uid()
        if (cell.isEmpty()) return
        val ref = root.child("incidents").child(cell).child(incidentId)
        // เจ้าของเคสอ่าน /incidents ไม่ได้ตามกฎ → ใช้ซองที่ถือไว้ (C2) · ผู้ช่วยเหลืออ่านได้
        val o = known?.let { Json.envelope(it) }
            ?: if (keepForArchive) withTimeoutOrNull(6000) { runCatching { ref.get().await() }.getOrNull() }?.let(::snapObj) else null
        val updates = HashMap<String, Any?>()
        if (keepForArchive && o != null) {
            val sealed = o.getJSONObject("sealed")
            val archiveKey = sealed.getJSONObject("recipients").optString(ARCHIVE_KEY_ID)
            if (archiveKey.isNotEmpty()) {
                sealed.put("recipients", JSONObject().put(ARCHIVE_KEY_ID, archiveKey))   // ตัดกุญแจผู้รับอื่นทิ้ง
                o.put("deleteAt", o.getLong("createdAt") + 90L * 24 * 3600_000)
                o.remove("owner")
                updates["archive/$incidentId"] = toFb(o)
            }
        }
        updates["incidents/$cell/$incidentId"] = null   // สถานะยังอยู่จนผู้ใช้ปิดเคส (clearStatus)
        root.updateChildren(updates).awaitW()
    }

    override fun observeIncidents(cells: List<String>): Flow<List<Envelope>> {
        if (cells.isEmpty()) return flowOf(emptyList())
        val flows = cells.map { c -> listen(root.child("incidents").child(c)) }
        return combine(flows) { snaps ->
            val now = System.currentTimeMillis()
            snaps.filterNotNull().flatMap { it.children.toList() }.mapNotNull { s ->
                runCatching { Json.envelope(snapObj(s)!!) }.getOrNull()
            }.filter { !it.closed }.sortedByDescending { it.createdAt }   // เคสที่ยังไม่จบไม่ซ่อนตามเวลา (ช่วยไม่สำเร็จ = ยังต้องเห็น)
        }
    }

    override suspend fun postStatus(incidentId: String, sealed: Sealed) {
        uid()
        root.child("status").child(incidentId).push().setValue(toFb(Json.sealed(sealed).put("owner", auth.currentUser?.uid))).awaitW()
    }

    override fun observeStatus(incidentId: String): Flow<List<Sealed>> = callbackFlow {
        val ref = root.child("status").child(incidentId)
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                trySend(s.children.mapNotNull { c -> snapObj(c)?.let { runCatching { Json.sealed(it) }.getOrNull() } })
            }
            override fun onCancelled(e: DatabaseError) { trySend(emptyList()) }
        }
        runCatching { uid() }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    override suspend fun markStatus(incidentId: String, familyKeyIds: List<String>, closedAt: Long?, expiresAt: Long) {
        val me = uid()
        val updates = HashMap<String, Any?>()
        updates["status/$incidentId/_meta"] = hashMapOf<String, Any?>("owner" to me, "closedAt" to closedAt, "expiresAt" to expiresAt)
        if (closedAt != null) familyKeyIds.filter { k -> k.none { it in ".#$[]/" } }.forEach { updates["familyInbox/$it/$incidentId/expiresAt"] = expiresAt }
        root.updateChildren(updates).awaitW()
    }

    override suspend fun postTrack(incidentId: String, sealed: Sealed) {
        val me = uid()
        root.child("track").child(incidentId).setValue(toFb(Json.sealed(sealed).put("uid", me)).let { (it as Map<*, *>) + ("at" to ServerValue.TIMESTAMP) }).awaitW()
    }

    override fun observeTrack(incidentId: String): Flow<Sealed?> = callbackFlow {
        val ref = root.child("track").child(incidentId)
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { trySend(snapObj(s)?.let { runCatching { Json.sealed(it) }.getOrNull() }) }
            override fun onCancelled(e: DatabaseError) { trySend(null) }
        }
        runCatching { uid() }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    override suspend fun clearTrack(incidentId: String) { runCatching { uid(); root.child("track").child(incidentId).removeValue().awaitW() } }

    override suspend fun setAssign(incidentId: String, a: Assign) {
        uid()
        val m = mutableMapOf<String, Any?>("by" to a.by, "at" to ServerValue.TIMESTAMP)
        a.dupOf?.let { m["dupOf"] = it }
        a.sealed?.let { m.putAll(toFb(Json.sealed(it)) as Map<String, Any?>) }
        root.child("assign").child(incidentId).setValue(m).awaitW()
    }

    override fun observeAssign(): Flow<Map<String, Assign>> = callbackFlow {
        val ref = root.child("assign")
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                trySend(s.children.mapNotNull { c ->
                    val o = snapObj(c) ?: return@mapNotNull null
                    c.key!! to Assign(o.optString("by"), o.optLong("at"), o.optString("dupOf").ifBlank { null },
                        if (o.has("ct")) runCatching { Json.sealed(o) }.getOrNull() else null)
                }.toMap())
            }
            override fun onCancelled(e: DatabaseError) { trySend(emptyMap()) }
        }
        runCatching { uid() }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    override suspend fun rescuerCounts(cell: String): List<PresenceInfo> {
        uid()
        return com.example.floodrescue.domain.Geohash.neighbors9(cell).flatMap { c ->
            val s = withTimeoutOrNull(6000) { runCatching { root.child("rescuers").child(c).get().await() }.getOrNull() } ?: return@flatMap emptyList()
            s.children.mapNotNull { v -> snapObj(v)?.let { PresenceInfo(c, it.optString("keyId"), it.optString("role").ifBlank { "rescuer" }, it.optLong("seenAt")) } }
        }
    }

    override suspend fun clearStatus(incidentId: String) {
        runCatching { uid(); root.child("status").child(incidentId).removeValue().awaitW() }
    }

    override fun observeFamilyInbox(familyKeyId: String): Flow<List<Envelope>> = callbackFlow {
        val ref = root.child("familyInbox").child(familyKeyId)
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                val now = System.currentTimeMillis()
                trySend(s.children.mapNotNull { c -> snapObj(c)?.let { runCatching { Json.envelope(it) }.getOrNull() } }.filter { now <= it.expiresAt })
            }
            override fun onCancelled(e: DatabaseError) { trySend(emptyList()) }
        }
        runCatching { uid() }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    // ---------- ค่าตั้ง / feedback / ใบรับ ----------
    override suspend fun archivePublicKey(): RecipientKey? = runCatching {
        uid()
        val o = snapObj(root.child("config").child("archivePub").get().awaitW(6000)) ?: return null
        RecipientKey(ARCHIVE_KEY_ID, o.getString("pub"))
    }.getOrNull()

    override suspend fun submitFeedback(fb: Feedback): Boolean = runCatching {
        uid()
        root.child("feedback").push().setValue(mapOf(
            "category" to fb.category, "rating" to fb.rating, "message" to fb.message, "contact" to fb.contact,
            "appVersion" to fb.appVersion, "mode" to fb.mode, "at" to ServerValue.TIMESTAMP,
        )).awaitW()
        true
    }.getOrDefault(false)

    override suspend fun submitConsentReceipt(installId: String, receipt: ConsentReceipt): Boolean = runCatching {
        uid()
        root.child("consentReceipts").child(installId).child(receipt.receiptId).setValue(mapOf(
            "policyVersion" to receipt.policyVersion, "granted" to receipt.granted, "at" to receipt.at, "appVersion" to receipt.appVersion,
        )).awaitW()
        true
    }.getOrDefault(false)

    override suspend fun fetchAppConfig(): AppConfig? = runCatching {
        withTimeoutOrNull(6000) { root.child("appConfig").child("android").get().await() }?.let(::snapObj)?.let(Json::appConfig)
    }.getOrNull()

    // ---------- สถิติออนไลน์ไม่ระบุตัวตน ----------
    private var pSid: String? = null
    private var pVer = ""
    private var pLang = ""
    private var pZone: String? = null
    private var pListener: ValueEventListener? = null

    override fun startPresence(version: String, lang: String) {
        runCatching {
            pVer = version; pLang = lang
            if (pListener != null) return
            if (pSid == null) pSid = OnlinePayload.newSid()
            val l = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) { if (s.getValue(Boolean::class.java) == true) writePresence() }
                override fun onCancelled(e: DatabaseError) {}
            }
            pListener = l
            db.getReference(".info/connected").addValueEventListener(l)
        }
    }

    private fun writePresence() {
        runCatching {
            val sid = pSid ?: return
            val go = {
                runCatching {
                    val ref = root.child("online").child(sid)
                    ref.onDisconnect().removeValue()
                    ref.setValue(OnlinePayload.build(pVer, pLang, pZone, ServerValue.TIMESTAMP))
                }
            }
            if (auth.currentUser != null) go() else auth.signInAnonymously().addOnSuccessListener { go() }
        }
    }

    override fun updatePresenceZone(zone: String) {
        runCatching {
            val z = zone.take(3)
            if (z == pZone) return
            pZone = z
            if (pListener != null) pSid?.let { sid -> if (auth.currentUser != null) root.child("online").child(sid).updateChildren(mapOf("z" to z, "t" to ServerValue.TIMESTAMP)) }
        }
    }

    override fun stopPresence() {
        runCatching {
            pListener?.let { db.getReference(".info/connected").removeEventListener(it) }
            pListener = null
            pSid?.let { if (auth.currentUser != null) root.child("online").child(it).removeValue() }
        }
    }
}
