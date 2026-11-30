package com.example.floodrescue.domain

/**
 * TriagePolicy v1 = สูตร TriageCalculator.evaluateLocation ของงาน 15.1a (ใช้จำนวนแทนรายชื่อ)
 * + กฎ UNKNOWN: ช่องสำคัญไม่ทราบ → ระดับขั้นต่ำ "เร่งด่วน" (HIGH)
 * ห้ามแก้สูตรตรง ๆ — ถ้าเปลี่ยนให้ขึ้น v2
 */
data class TriageResult(
    val priority: TriagePriority,
    val score: Int,
    val totalPeople: Int,
    val incomplete: Boolean,
    val equipment: List<String>,
    val policy: String = "triage-v1",
)

object TriagePolicy {
    fun evaluate(d: IncidentDraft): TriageResult {
        val bed = d.bedridden ?: 0
        val cant = d.cannotSelfHelp ?: 0
        val chronic = d.diseases.size
        val vulnerable = (d.elders ?: 0) + (d.children ?: 0)
        val total = maxOf(d.totalPeople ?: 0, bed, vulnerable, 1)
        val score = bed * 100 + cant * 70 + chronic * 40 + vulnerable * 25 + total * 5
        var p = when {
            bed >= 1 || cant >= 1 -> TriagePriority.CRITICAL
            chronic >= 1 || vulnerable >= 2 -> TriagePriority.HIGH
            vulnerable == 1 || total >= 4 -> TriagePriority.MEDIUM
            else -> TriagePriority.NORMAL
        }
        val incomplete = listOf(d.bedridden, d.cannotSelfHelp, d.elders, d.children).any { it == null }
        if (incomplete && p.level < TriagePriority.HIGH.level) p = TriagePriority.HIGH
        val eq = mutableListOf("เสื้อชูชีพ $total ตัว", "น้ำดื่มและอาหารยังชีพ")
        if (bed >= 1) {
            eq += "เปลสนามเคลื่อนย้ายผู้ป่วยติดเตียง ($bed เตียง)"; eq += "ทีมแพทย์ฉุกเฉิน / เรือท้องแบนขนาดใหญ่"
        } else if (cant >= 1) eq += "อุปกรณ์พยุงตัวและเจ้าหน้าที่ช่วยพยุง ($cant คน)"
        if (chronic >= 1) eq += "เวชภัณฑ์/ยาประจำตัว (${d.diseases.joinToString(", ")})"
        if ((d.children ?: 0) >= 1) eq += "ชูชีพเด็กเล็กและนม/อาหารเด็ก"
        return TriageResult(p, score, total, incomplete, eq)
    }
}
