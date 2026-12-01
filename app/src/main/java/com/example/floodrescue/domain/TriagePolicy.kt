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
    val equipmentKeys: List<EqItem> = emptyList(),
)

/** รายการอุปกรณ์แบบ key ภาษา + ค่าที่ใส่ใน {n} / {list} */
data class EqItem(val key: String, val args: Map<String, String> = emptyMap())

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
        // v0.3.0: แต่ละรายการมี key ภาษา (i18n/*/common.json "eq.*") ให้หน้าจอแสดงตามภาษาผู้ดู · ข้อความไทยคงไว้ในซอง (ซองเก่า/แอปเก่า)
        val eq = mutableListOf<String>()
        val eqKeys = mutableListOf<EqItem>()
        fun add(th: String, key: String, vararg args: Pair<String, String>) { eq += th; eqKeys += EqItem(key, mapOf(*args)) }
        add("เสื้อชูชีพ $total ตัว", "eq.lifejackets", "n" to "$total")
        add("น้ำดื่มและอาหารยังชีพ", "eq.water_food")
        if (bed >= 1) {
            add("เปลสนามเคลื่อนย้ายผู้ป่วยติดเตียง ($bed เตียง)", "eq.stretcher", "n" to "$bed"); add("ทีมแพทย์ฉุกเฉิน / เรือท้องแบนขนาดใหญ่", "eq.medic_boat")
        } else if (cant >= 1) add("อุปกรณ์พยุงตัวและเจ้าหน้าที่ช่วยพยุง ($cant คน)", "eq.support", "n" to "$cant")
        if (chronic >= 1) add("เวชภัณฑ์/ยาประจำตัว (${d.diseases.joinToString(", ")})", "eq.meds", "list" to d.diseases.joinToString(", "))
        if ((d.children ?: 0) >= 1) add("ชูชีพเด็กเล็กและนม/อาหารเด็ก", "eq.child")
        if ("medical" in hz) add("ทีมแพทย์ฉุกเฉิน / ชุดปฐมพยาบาล", "eq.medic")
        if ("electric" in hz) add("ประสานการไฟฟ้าตัดไฟก่อนลงน้ำ · ถุงมือ/รองเท้ากันไฟฟ้า", "eq.electric")
        if ("snake" in hz) add("ไม้หนีบงู/ทีมจับสัตว์เลื้อยคลาน · รองเท้าบูทสูง", "eq.snake")
        if ("pet" in hz) add("กรงหรือสายจูงสัตว์เลี้ยง", "eq.pet")
        if ("vehicle" in hz) add("ทีมกู้ภัยทางน้ำ/เชือกโยน · ค้อนทุบกระจกรถ", "eq.vehicle")
        else if ("trapped" in hz || roof) add("เรือ + เชือกโยน/ห่วงชูชีพ (ผู้ติดค้าง)", "eq.trapped")
        return TriageResult(p, score, total, incomplete, eq, equipmentKeys = eqKeys)
    }
}
