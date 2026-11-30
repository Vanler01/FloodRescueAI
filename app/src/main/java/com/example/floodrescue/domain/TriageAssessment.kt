package com.example.floodrescue.domain
import com.example.floodrescue.data.local.VictimPersonEntity
// ระดับความเร่งด่วนในการกู้ภัย (เรียงตามลำดับความสำคัญ)
enum class TriagePriority(val level: Int, val labelTh: String, val colorHex: Long) {
CRITICAL(4, "วิกฤตสีแดง (ด่วนที่สุด)", 0xFFD32F2F),
HIGH(3, "เร่งด่วนสีส้ม", 0xFFF57C00),
MEDIUM(2, "เฝ้าระวังสีเหลือง", 0xFFFBC02D),
NORMAL(1, "ทั่วไปสีเขียว", 0xFF388E3C)
}
// ผลลัพธ์การวิเคราะห์เพื่อวางแผนกู้ภัยในแต่ละจุด
data class TriageAssessment(
val priority: TriagePriority,
val score: Int,
val totalPeople: Int,
val bedriddenCount: Int,
val cannotSelfHelpCount: Int,
val vulnerableAgeCount: Int, // เด็กเล็ก (< 5 ปี) หรือผู้สูงอายุ (>= 60 ปี)
val chronicDiseaseCount: Int,
val recommendedEquipment: List<String>
)
object TriageCalculator {
/**
* คำนวณความเร่งด่วนและอุปกรณ์ที่ต้องเตรียมจากรายชื่อผู้ประสบภัยในจุดนั้น
*/
fun evaluateLocation(victims: List<VictimPersonEntity>): TriageAssessment {
if (victims.isEmpty()) {
return TriageAssessment(
priority = TriagePriority.NORMAL,
score = 0,
totalPeople = 0,
bedriddenCount = 0,
cannotSelfHelpCount = 0,
vulnerableAgeCount = 0,
chronicDiseaseCount = 0,
recommendedEquipment = listOf("เสื้อชูชีพมาตรฐาน")
)
}
val bedriddenCount = victims.count { it.isBedridden }
val cannotSelfHelpCount = victims.count { it.cannotSelfHelp }
// หมายเหตุ: หลีกเลี่ยงการใช้เครื่องหมายเปรียบเทียบตรงๆ ในเอกสาร แต่ในโค้ดใช้ได้ปกติ
val vulnerableAgeCount = victims.count { it.age <= 5 || it.age >= 60 }
val chronicDiseaseCount = victims.count { it.chronicDisease.isNotBlank() }
// คำนวณคะแนนความเร่งด่วน (Weight Scoring)
val score = (bedriddenCount * 100) +
(cannotSelfHelpCount * 70) +
(chronicDiseaseCount * 40) +
(vulnerableAgeCount * 25) +
(victims.size * 5)
// จัดระดับ Triage Priority
val priority = when {
bedriddenCount >= 1 || cannotSelfHelpCount >= 1 -> TriagePriority.CRITICAL
chronicDiseaseCount >= 1 || vulnerableAgeCount >= 2 -> TriagePriority.HIGH
vulnerableAgeCount == 1 || victims.size >= 4 -> TriagePriority.MEDIUM
else -> TriagePriority.NORMAL
}
// วิเคราะห์อุปกรณ์และทรัพยากรที่ทีมกู้ภัยต้องเตรียม
val equipment = mutableListOf("เสื้อชูชีพ ${victims.size} ตัว", "น้ำดื่มและอาหารยังชีพ")
if (bedriddenCount >= 1) {
equipment.add("เปลสนามเคลื่อนย้ายผู้ป่วยติดเตียง ($bedriddenCount เตียง)")
equipment.add("ทีมแพทย์ฉุกเฉิน / เรือท้องแบนขนาดใหญ่")
} else if (cannotSelfHelpCount >= 1) {
equipment.add("อุปกรณ์พยุงตัวและเจ้าหน้าที่ช่วยพยุง ($cannotSelfHelpCount คน)")
}
if (chronicDiseaseCount >= 1) {
val diseases = victims.mapNotNull { it.chronicDisease.takeIf(String::isNotBlank)
}.distinct()
equipment.add("เวชภัณฑ์/ยาประจำตัว (${diseases.joinToString(", ")})")
}
if (victims.any { it.age <= 5 }) {
equipment.add("ชูชีพเด็กเล็กและนม/อาหารเด็ก")
}
return TriageAssessment(
priority = priority,
score = score,
totalPeople = victims.size,
bedriddenCount = bedriddenCount,
cannotSelfHelpCount = cannotSelfHelpCount,
vulnerableAgeCount = vulnerableAgeCount,
chronicDiseaseCount = chronicDiseaseCount,
recommendedEquipment = equipment
)
}
}
