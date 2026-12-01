package com.example.floodrescue.domain

/**
 * TriagePolicy v1 = สูตร TriageCalculator.evaluateLocation ของงาน 15.1a (ใช้จำนวนแทนรายชื่อ)
 * + กฎ UNKNOWN: ช่องสำคัญไม่ทราบ → ระดับขั้นต่ำ "เร่งด่วน" (HIGH)
 * v2 (1 ธ.ค. 2569): เพิ่มปุ่มลัดอันตราย — ไม่มี hazards = คะแนน/ระดับเท่า v1 ทุกกรณี
 *   medical (ต้องรักษาด่วน) → วิกฤต +90 · electric (ไฟฟ้ารั่ว) → อย่างน้อยเร่งด่วน +60 · snake → อย่างน้อยเร่งด่วน +50 · pet → +10 (ไม่เปลี่ยนระดับ)
 * v3 (2 ธ.ค. 2569): สถานการณ์จากข้อความ (SITUATIONS) — ไม่มีสถานการณ์และน้ำไม่ถึงหลังคา = คะแนน/ระดับเท่า v2
 *   vehicle (ติดในรถ) → วิกฤต +80 · trapped + (น้ำขึ้นเร็ว หรือ ไฟฟ้ารั่ว หรือ น้ำ ≥ อก) → วิกฤต · น้ำถึงหลังคา → วิกฤต +60
 *   trapped +60 / rising +30 / unsafe +30 → อย่างน้อยเร่งด่วน
 *   safe (ยังอยู่ได้) + ข้อมูลครบ + ไม่มีสัญญาณอันตราย → ทั่วไป (เขียว) · ข้อมูลไม่ครบยัง ≥ เร่งด่วนเสมอ (กฎ UNKNOWN)
 *   ต้องตรงกับ triage() ใน web/src/frcore.js · เทสต์ร่วม web/test/vectors/triage_v3.json
 */
data class TriageResult(
    val priority: TriagePriority,
    val score: Int,
    val totalPeople: Int,
    val incomplete: Boolean,
    val equipment: List<String>,
    val policy: String = "triage-v3",
)

object TriagePolicy {
    private val DANGER = setOf("electric", "snake", "vehicle", "trapped", "rising", "unsafe")

    fun evaluate(d: IncidentDraft): TriageResult {
        val bed = d.bedridden ?: 0
        val cant = d.cannotSelfHelp ?: 0
        val chronic = d.diseases.size
        val vulnerable = (d.elders ?: 0) + (d.children ?: 0)
        val total = maxOf(d.totalPeople ?: 0, bed, vulnerable, 1)
        val hz = d.hazards.toSet()
        val roof = (d.water ?: 0) >= 5
        val score = bed * 100 + cant * 70 + chronic * 40 + vulnerable * 25 + total * 5 +
            (if ("medical" in hz) 90 else 0) + (if ("electric" in hz) 60 else 0) + (if ("snake" in hz) 50 else 0) + (if ("pet" in hz) 10 else 0) +
            (if ("vehicle" in hz) 80 else 0) + (if ("trapped" in hz) 60 else 0) + (if ("rising" in hz) 30 else 0) +
            (if ("unsafe" in hz) 30 else 0) + (if (roof) 60 else 0)
        val trappedDeep = "trapped" in hz && ("rising" in hz || "electric" in hz || (d.water ?: 0) >= 4)
        var p = when {
            bed >= 1 || cant >= 1 || "medical" in hz -> TriagePriority.CRITICAL
            "vehicle" in hz || trappedDeep || roof -> TriagePriority.CRITICAL
            "electric" in hz || "snake" in hz -> TriagePriority.HIGH
            "trapped" in hz || "rising" in hz || "unsafe" in hz -> TriagePriority.HIGH
            chronic >= 1 || vulnerable >= 2 -> TriagePriority.HIGH
            vulnerable == 1 || total >= 4 -> TriagePriority.MEDIUM
            else -> TriagePriority.NORMAL
        }
        val incomplete = listOf(d.bedridden, d.cannotSelfHelp, d.elders, d.children).any { it == null }
        val danger = p == TriagePriority.CRITICAL || hz.any { it in DANGER } || chronic >= 1 || vulnerable >= 2
        if ("safe" in hz && !incomplete && !danger) p = TriagePriority.NORMAL
        if (incomplete && p.level < TriagePriority.HIGH.level) p = TriagePriority.HIGH
        val eq = mutableListOf("เสื้อชูชีพ $total ตัว", "น้ำดื่มและอาหารยังชีพ")
        if (bed >= 1) {
            eq += "เปลสนามเคลื่อนย้ายผู้ป่วยติดเตียง ($bed เตียง)"; eq += "ทีมแพทย์ฉุกเฉิน / เรือท้องแบนขนาดใหญ่"
        } else if (cant >= 1) eq += "อุปกรณ์พยุงตัวและเจ้าหน้าที่ช่วยพยุง ($cant คน)"
        if (chronic >= 1) eq += "เวชภัณฑ์/ยาประจำตัว (${d.diseases.joinToString(", ")})"
        if ((d.children ?: 0) >= 1) eq += "ชูชีพเด็กเล็กและนม/อาหารเด็ก"
        if ("medical" in hz) eq += "ทีมแพทย์ฉุกเฉิน / ชุดปฐมพยาบาล"
        if ("electric" in hz) eq += "ประสานการไฟฟ้าตัดไฟก่อนลงน้ำ · ถุงมือ/รองเท้ากันไฟฟ้า"
        if ("snake" in hz) eq += "ไม้หนีบงู/ทีมจับสัตว์เลื้อยคลาน · รองเท้าบูทสูง"
        if ("pet" in hz) eq += "กรงหรือสายจูงสัตว์เลี้ยง"
        if ("vehicle" in hz) eq += "ทีมกู้ภัยทางน้ำ/เชือกโยน · ค้อนทุบกระจกรถ"
        else if ("trapped" in hz || roof) eq += "เรือ + เชือกโยน/ห่วงชูชีพ (ผู้ติดค้าง)"
        return TriageResult(p, score, total, incomplete, eq)
    }
}
