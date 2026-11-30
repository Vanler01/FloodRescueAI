package com.example.floodrescue.data

import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.data.crypto.Sealed
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.IncidentDraft
import com.example.floodrescue.domain.TriagePriority
import com.example.floodrescue.domain.TriageResult
import org.json.JSONArray
import org.json.JSONObject

/** ซองในฐานข้อมูล (สิ่งที่ server เห็น: ไม่มีพิกัด/ข้อมูลส่วนตัวที่อ่านออก) */
data class Envelope(
    val id: String,
    val cell: String,
    val createdAt: Long,
    val expiresAt: Long,
    val casePub: RecipientKey,        // กุญแจชั่วคราวของเคส ใช้เข้ารหัสสถานะตอบกลับ
    val sealed: Sealed,
    val closed: Boolean = false,
    val env: Int = com.example.floodrescue.data.crypto.CryptoBox.ENV_VERSION,
    val schema: String = "incident/1",
    val suite: String = com.example.floodrescue.data.crypto.CryptoBox.SUITE,
) {
    val hasArchive get() = ARCHIVE_KEY_ID in sealed.recipients
}

const val ARCHIVE_KEY_ID = "archive-v1"

enum class CaseStatus(val labelTh: String) {
    SENT("ส่งคำขอแล้ว"), ACCEPTED("ผู้ช่วยเหลือรับเคสแล้ว"), EN_ROUTE("กำลังเดินทาง"),
    ARRIVED("ถึงจุดเกิดเหตุ"), RESCUED("ช่วยเหลือสำเร็จ"), CANCELLED("ยกเลิกแล้ว");
    fun next(): CaseStatus? = when (this) {
        SENT -> ACCEPTED; ACCEPTED -> EN_ROUTE; EN_ROUTE -> ARRIVED; ARRIVED -> RESCUED; else -> null
    }
}

data class StatusUpdate(val status: CaseStatus, val at: Long, val by: String, val note: String = "")

/** ข้อมูลในซอง (อ่านได้เฉพาะผู้รับ) */
data class IncidentPayload(
    val draft: IncidentDraft,
    val priority: TriagePriority,
    val score: Int,
    val incomplete: Boolean,
    val equipment: List<String>,
    val lat: Double?,                 // null = ไม่มี GPS
    val lng: Double?,
    val approxLat: Double,            // กลางช่อง geohash
    val approxLng: Double,
    val profile: Map<String, String>, // เฉพาะช่องที่ผู้ใช้ยินยอมให้แชร์
    val note: String,                 // ข้อความที่ผู้ใช้พิมพ์/พูด
    val createdAt: Long,
    val reply: List<RecipientKey>,    // ผู้รับซองสถานะ: กุญแจเคส + ครอบครัว + คลัง
) {
    val hasGps get() = lat != null && lng != null
    val navLat get() = lat ?: approxLat
    val navLng get() = lng ?: approxLng
}

data class Feedback(
    val category: String,      // ใช้งานยาก / บั๊ก / ข้อเสนอ / อื่น ๆ
    val rating: Int,           // 1–5
    val message: String,
    val contact: String,       // ว่าง ถ้าไม่ยินยอม FEEDBACK_CONTACT
    val appVersion: String,
    val mode: String,          // user / rescuer
    val at: Long,
)

// ---------------- JSON (org.json มีใน Android อยู่แล้ว) ----------------
object Json {
    fun key(k: RecipientKey) = JSONObject().put("keyId", k.keyId).put("pub", k.pub)
    fun key(o: JSONObject) = RecipientKey(o.getString("keyId"), o.getString("pub"))

    fun sealed(s: Sealed) = JSONObject().put("iv", s.iv).put("ct", s.ct)
        .put("recipients", JSONObject(s.recipients as Map<*, *>))
    fun sealed(o: JSONObject): Sealed {
        val r = o.getJSONObject("recipients")
        return Sealed(r.keys().asSequence().associateWith { r.getString(it) }, o.getString("iv"), o.getString("ct"))
    }

    fun envelope(e: Envelope) = JSONObject().put("id", e.id).put("cell", e.cell).put("createdAt", e.createdAt)
        .put("expiresAt", e.expiresAt).put("casePub", key(e.casePub)).put("sealed", sealed(e.sealed))
        .put("closed", e.closed).put("env", e.env).put("schema", e.schema).put("suite", e.suite)
    fun envelope(o: JSONObject) = Envelope(
        o.getString("id"), o.getString("cell"), o.getLong("createdAt"), o.getLong("expiresAt"),
        key(o.getJSONObject("casePub")), sealed(o.getJSONObject("sealed")), o.optBoolean("closed", false),
        o.optInt("env", 1), o.optString("schema", "incident/1"), o.optString("suite"),
    )

    private fun JSONObject.optIntOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun JSONObject.optDoubleOrNull(k: String): Double? = if (has(k) && !isNull(k)) getDouble(k) else null

    fun draft(d: IncidentDraft) = JSONObject().apply {
        put("elders", d.elders ?: JSONObject.NULL); put("children", d.children ?: JSONObject.NULL)
        put("bedridden", d.bedridden ?: JSONObject.NULL); put("cannotSelfHelp", d.cannotSelfHelp ?: JSONObject.NULL)
        put("diseases", JSONArray(d.diseases)); put("totalPeople", d.totalPeople ?: JSONObject.NULL)
        put("totalIsEstimate", d.totalIsEstimate); put("water", d.water ?: JSONObject.NULL)
        put("waterLabel", d.waterLabel); put("landmark", d.landmark); put("source", d.source)
        put("hazards", JSONArray(d.hazards))
    }
    fun draft(o: JSONObject) = IncidentDraft(
        o.optIntOrNull("elders"), o.optIntOrNull("children"), o.optIntOrNull("bedridden"), o.optIntOrNull("cannotSelfHelp"),
        o.getJSONArray("diseases").let { a -> List(a.length()) { a.getString(it) } }, o.optIntOrNull("totalPeople"),
        o.optBoolean("totalIsEstimate"), o.optIntOrNull("water"), o.optString("waterLabel"), o.optString("landmark"), o.optString("source"),
        o.optJSONArray("hazards")?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList(),   // ซองเก่า (v0.2.1) ไม่มีช่องนี้
    ).validated()

    fun payload(p: IncidentPayload) = JSONObject().apply {
        put("draft", draft(p.draft)); put("priority", p.priority.name); put("score", p.score)
        put("incomplete", p.incomplete); put("equipment", JSONArray(p.equipment))
        put("lat", p.lat ?: JSONObject.NULL); put("lng", p.lng ?: JSONObject.NULL)
        put("approxLat", p.approxLat); put("approxLng", p.approxLng)
        put("profile", JSONObject(p.profile as Map<*, *>)); put("note", p.note); put("createdAt", p.createdAt)
        put("reply", JSONArray(p.reply.map { key(it) }))
    }
    fun payload(o: JSONObject): IncidentPayload {
        val prof = o.getJSONObject("profile")
        val reply = o.getJSONArray("reply")
        val eq = o.getJSONArray("equipment")
        return IncidentPayload(
            draft(o.getJSONObject("draft")), TriagePriority.entries.firstOrNull { it.name == o.optString("priority") } ?: TriagePriority.HIGH, o.getInt("score"),
            o.getBoolean("incomplete"), List(eq.length()) { eq.getString(it) },
            o.optDoubleOrNull("lat"), o.optDoubleOrNull("lng"), o.getDouble("approxLat"), o.getDouble("approxLng"),
            prof.keys().asSequence().associateWith { prof.getString(it) }, o.optString("note"), o.getLong("createdAt"),
            List(reply.length()) { key(reply.getJSONObject(it)) },
        )
    }

    fun status(s: StatusUpdate) = JSONObject().put("status", s.status.name).put("at", s.at).put("by", s.by).put("note", s.note)
    fun status(o: JSONObject): StatusUpdate? {
        val st = CaseStatus.entries.firstOrNull { it.name == o.optString("status") } ?: return null
        return StatusUpdate(st, o.optLong("at"), o.optString("by"), o.optString("note"))
    }

    fun appConfig(o: JSONObject) = AppConfig(
        o.optString("latestVersionName", "0.0.0"), o.optInt("latestVersionCode", 0), o.optInt("minSupportedVersionCode", 0),
        o.optInt("criticalVersionCode", 0), o.optString("criticalMessage"), o.optString("downloadUrl"), o.optString("changelog"),
    )
    fun appConfig(c: AppConfig) = JSONObject().put("latestVersionName", c.latestVersionName).put("latestVersionCode", c.latestVersionCode)
        .put("minSupportedVersionCode", c.minSupportedVersionCode).put("criticalVersionCode", c.criticalVersionCode)
        .put("criticalMessage", c.criticalMessage).put("downloadUrl", c.downloadUrl).put("changelog", c.changelog)
}

fun TriageResult.toPayload(
    draft: IncidentDraft, lat: Double?, lng: Double?, approxLat: Double, approxLng: Double,
    profile: Map<String, String>, note: String, createdAt: Long, reply: List<RecipientKey>,
) = IncidentPayload(draft, priority, score, incomplete, equipment, lat, lng, approxLat, approxLng, profile, note, createdAt, reply)
