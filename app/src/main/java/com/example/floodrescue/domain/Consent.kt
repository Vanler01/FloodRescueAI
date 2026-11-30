package com.example.floodrescue.domain

/** เวอร์ชันนโยบายปัจจุบัน (ไฟล์นโยบายใน policy/ เวอร์ชัน 2) — เปลี่ยนเลขนี้ = แอปถามยินยอมใหม่ */
const val POLICY_VERSION = 2

/** รายการความยินยอมแบบแอปธนาคาร: ติ๊กทีละข้อ · ข้อเลือกได้ไม่มีการติ๊กไว้ก่อน */
enum class ConsentItem(val required: Boolean, val title: String, val detail: String) {
    POLICY(true, "ยอมรับนโยบายความเป็นส่วนตัว", "อ่านแล้วเข้าใจว่าแอปเก็บและส่งข้อมูลอะไร ถึงใคร นานแค่ไหน"),
    TERMS(true, "ยอมรับข้อตกลงการใช้งาน", "แอปนี้ไม่แทนสายด่วน อันตรายถึงชีวิตโทร 1669"),
    LOCATION_SOS(true, "ใช้ตำแหน่งตอนกดขอความช่วยเหลือ", "ขอพิกัดเฉพาะตอนกด SOS เข้ารหัสส่งถึงผู้ช่วยเหลือใกล้คุณ ไม่ติดตามตลอดเวลา"),
    AI_CLOUD_SCRUBBED(false, "ให้ AI บนคลาวด์ช่วยกรอกข้อมูล (ลบข้อมูลส่วนตัวก่อน)", "ลบชื่อ เบอร์ บ้านเลขที่ ก่อนส่ง · ไม่ส่งพิกัด · ผู้ให้บริการ AI ฟรีบางรายอาจนำข้อความไปพัฒนาโมเดล"),
    AI_CLOUD_FULL(false, "อนุญาตให้ส่งข้อความเต็มให้ AI (แม่นขึ้น)", "ส่งข้อความทั้งหมดที่พูด รวมชื่อ/เบอร์ถ้าพูดไว้ · ไม่ส่งพิกัด · ต้องเปิดข้อบนก่อน"),
    ARCHIVE_90D(false, "เก็บบันทึกเหตุการณ์แบบปิดผนึก 90 วัน", "เปิดได้เฉพาะเมื่อหน่วยงานรัฐขอโดยมีหนังสือ แล้วลบอัตโนมัติ"),
    SHARE_NAME(false, "แชร์ชื่อกับผู้ช่วยเหลือตอน SOS", "ช่วยให้เรียกชื่อและยืนยันตัวได้"),
    SHARE_PHONE(false, "แชร์เบอร์โทรกับผู้ช่วยเหลือตอน SOS", "ผู้ช่วยเหลือโทรกลับหาคุณได้"),
    SHARE_ADDRESS(false, "แชร์ที่อยู่/จุดสังเกตกับผู้ช่วยเหลือตอน SOS", "ใช้เมื่อ GPS คลาดเคลื่อน"),
    SHARE_HEALTH(false, "แชร์ข้อมูลสุขภาพกับผู้ช่วยเหลือตอน SOS", "โรคประจำตัว กรุ๊ปเลือด ยาที่ใช้ — เป็นข้อมูลอ่อนไหว"),
    FEEDBACK_CONTACT(false, "ให้ติดต่อกลับเรื่องข้อเสนอแนะได้", "แนบช่องทางติดต่อที่คุณกรอกไปกับข้อเสนอแนะ"),
}

data class ConsentRecord(
    val policyVersion: Int,
    val granted: Set<ConsentItem>,
    val at: Long,
    val receiptId: String,
    val installId: String,
)

/** ใบรับความยินยอมที่ส่งขึ้น server — ไม่มีชื่อ/เบอร์/ที่อยู่ */
data class ConsentReceipt(
    val receiptId: String,
    val policyVersion: Int,
    val granted: List<String>,
    val at: Long,
    val appVersion: String,
)

/** ทุกฟีเจอร์ถามที่นี่ก่อนใช้ข้อมูล */
object ConsentGate {
    fun isValid(r: ConsentRecord?): Boolean =
        r != null && r.policyVersion == POLICY_VERSION && ConsentItem.entries.filter { it.required }.all { it in r.granted }

    fun aiLevel(r: ConsentRecord?): AiLevel = when {
        r == null -> AiLevel.LOCAL
        ConsentItem.AI_CLOUD_FULL in r.granted && ConsentItem.AI_CLOUD_SCRUBBED in r.granted -> AiLevel.CLOUD_FULL
        ConsentItem.AI_CLOUD_SCRUBBED in r.granted -> AiLevel.CLOUD_SCRUBBED
        else -> AiLevel.LOCAL
    }

    fun allows(r: ConsentRecord?, item: ConsentItem) = r != null && item in r.granted

    /** ข้อมูลโปรไฟล์ที่แนบไปกับ SOS ได้ ตามที่ยินยอมไว้ */
    fun shareableProfile(r: ConsentRecord?, p: Profile): Map<String, String> = buildMap {
        if (allows(r, ConsentItem.SHARE_NAME) && p.name.isNotBlank()) put("name", p.name)
        if (allows(r, ConsentItem.SHARE_PHONE) && p.phone.isNotBlank()) put("phone", p.phone)
        if (allows(r, ConsentItem.SHARE_ADDRESS)) {
            if (p.address.isNotBlank()) put("address", p.address)
            if (p.landmark.isNotBlank()) put("landmark", p.landmark)
        }
        if (allows(r, ConsentItem.SHARE_HEALTH)) {
            if (p.diseases.isNotBlank()) put("diseases", p.diseases)
            if (p.bloodType.isNotBlank()) put("bloodType", p.bloodType)
            if (p.medications.isNotBlank()) put("medications", p.medications)
        }
    }

    fun receiptOf(r: ConsentRecord, appVersion: String) =
        ConsentReceipt(r.receiptId, r.policyVersion, r.granted.map { it.name }.sorted(), r.at, appVersion)
}

/** ข้อมูลของฉัน — เก็บในเครื่องแบบเข้ารหัส */
data class Profile(
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val landmark: String = "",
    val householdTotal: Int? = null,
    val elders: Int? = null,
    val children: Int? = null,
    val bedridden: Int? = null,
    val diseases: String = "",
    val bloodType: String = "",
    val medications: String = "",
)
