package com.example.floodrescue.domain

/**
 * แปลงคำพูด/ข้อความ → ช่องฟอร์ม (พอร์ตจาก webapp/core.js ที่ test แล้วใน v0.1.0)
 * AI มีหน้าที่แค่นี้: ไม่ตัดสินความเร่งด่วน ไม่เห็นพิกัด ไม่เลือกผู้รับ
 * ค่า null = UNKNOWN (ไม่ทราบ)
 */
data class IncidentDraft(
    val elders: Int? = null,
    val children: Int? = null,
    val bedridden: Int? = null,
    val cannotSelfHelp: Int? = null,
    val diseases: List<String> = emptyList(),
    val totalPeople: Int? = null,
    val totalIsEstimate: Boolean = false,
    val water: Int? = null,          // 1 ข้อเท้า … 5 หลังคา
    val waterLabel: String = "",
    val landmark: String = "",
    val source: String = "manual",
    /** ปุ่มลัดอันตราย/ความต้องการพิเศษ (ดู HAZARDS) — ซองข้ามแพลตฟอร์มใช้ id เดียวกับเว็บ */
    val hazards: List<String> = emptyList(),
) {
    /** schema validation: ค่าผิดรูปแบบ → UNKNOWN */
    fun validated(): IncidentDraft {
        fun ok(v: Int?) = v?.takeIf { it in 0..50 }
        return copy(
            elders = ok(elders), children = ok(children), bedridden = ok(bedridden),
            cannotSelfHelp = ok(cannotSelfHelp), totalPeople = ok(totalPeople),
            water = water?.takeIf { it in 1..5 },
            diseases = diseases.take(10), landmark = landmark.take(120),
            hazards = hazards.filter { it in HAZARDS }.distinct(),
        )
    }
}

/** id ปุ่มลัด → ป้ายไทย (ต้องตรงกับ HAZARDS ใน web/src/frcore.js) */
val HAZARDS = linkedMapOf(
    "medical" to "ต้องการการรักษาด่วน",
    "electric" to "มีไฟฟ้ารั่ว",
    "snake" to "งู/สัตว์เลื้อยคลานอันตราย",
    "pet" to "สุนัข/แมว/สัตว์เลี้ยงหายหรือติดอยู่",
)

object ThaiNumbers {
    private val words = mapOf("หนึ่ง" to 1, "สอง" to 2, "สาม" to 3, "สี่" to 4, "ห้า" to 5,
        "หก" to 6, "เจ็ด" to 7, "แปด" to 8, "เก้า" to 9, "สิบ" to 10)
    const val PATTERN = "([0-9๐-๙]+|หนึ่ง|สอง|สาม|สี่|ห้า|หก|เจ็ด|แปด|เก้า|สิบ)"
    fun parse(s: String?): Int? {
        if (s == null) return null
        words[s]?.let { return it }
        val d = s.map { c -> if (c in '๐'..'๙') ('0' + (c - '๐')) else c }.joinToString("")
        return d.toIntOrNull()
    }
}

object KeywordExtractor {
    private val ELDERS = listOf("ผู้สูงอายุ", "คนแก่", "คนชรา", "ผู้เฒ่า", "ยาย", "ย่า", "ปู่", "ทวด", "ตา(?![มยกงนบดลวหสค])")
    private val CHILDREN = listOf("ทารก", "เด็กอ่อน", "เด็กเล็ก", "ลูกอ่อน", "ลูกเล็ก", "เด็ก", "ลูก", "หลาน")
    private val BEDRIDDEN = Regex("ติดเตียง|อัมพาต|ลุกไม่ได้|ลุกไม่ไหว")
    private val CANNOT_SELF_HELP = Regex("เดินไม่ได้|เดินไม่ไหว|ช่วยตัวเองไม่ได้|รถเข็น|พิการ|ขาหัก|บาดเจ็บ|ตาบอด|หมดสติ|ไม่รู้สึกตัว|หายใจไม่ออก|จมน้ำ")
    private val DISEASES = listOf(
        "เบาหวาน" to "เบาหวาน", "ความดัน" to "ความดัน", "หัวใจ" to "โรคหัวใจ", "ฟอกไต" to "ฟอกไต",
        "หอบหืด|หอบ" to "หอบหืด", "มะเร็ง" to "มะเร็ง", "ลมชัก" to "ลมชัก", "ตั้งครรภ์|ท้องแก่|คนท้อง" to "ตั้งครรภ์",
        "ออกซิเจน" to "ต้องใช้ออกซิเจน", "ไตวาย|โรคไต" to "โรคไต",
    )
    private val WATER = listOf(
        Triple(Regex("หลังคา"), 5, "ถึงหลังคา"), Triple(Regex("ชั้น\\s*(2|สอง)|ชั้นบน"), 4, "ท่วมชั้นล่างมิด"),
        Triple(Regex("ถึงคอ|ระดับคอ"), 4, "ถึงคอ"), Triple(Regex("ถึงอก|ระดับอก|อก"), 4, "ถึงอก"),
        Triple(Regex("เอว"), 3, "ถึงเอว"), Triple(Regex("เข่า"), 2, "ถึงเข่า"), Triple(Regex("ข้อเท้า|ตาตุ่ม"), 1, "ถึงข้อเท้า"),
    )
    private val N = ThaiNumbers.PATTERN

    private fun countGroup(text: String, words: List<String>): Int? {
        var count = 0
        var matched = false
        var used = text
        for (w in words) {
            val after = Regex("($w)\\s*$N\\s*(คน)?(?!\\s*(ขวบ|ปี|เดือน))")
            val before = Regex("$N\\s*(คน)?\\s*($w)")
            used = after.replace(used) { m -> count += ThaiNumbers.parse(m.groupValues[2]) ?: 1; matched = true; " ".repeat(m.value.length) }
            used = before.replace(used) { m -> count += ThaiNumbers.parse(m.groupValues[1]) ?: 1; matched = true; " ".repeat(m.value.length) }
            used = Regex(w).replace(used) { m -> count += 1; matched = true; " ".repeat(m.value.length) }
        }
        return if (matched) count else null
    }

    fun extract(text: String): IncidentDraft {
        val t = text.trim()
        if (t.isEmpty()) return IncidentDraft(source = "keyword")
        val elders = countGroup(t, ELDERS)
        val children = countGroup(t, CHILDREN)
        val bed = if (BEDRIDDEN.containsMatchIn(t)) {
            Regex("$N\\s*คน\\s*ติดเตียง").find(t)?.let { ThaiNumbers.parse(it.groupValues[1]) } ?: 1
        } else 0
        val cant = if (CANNOT_SELF_HELP.containsMatchIn(t)) 1 else 0
        val diseases = DISEASES.filter { Regex(it.first).containsMatchIn(t) }.map { it.second }.distinct()
        val water = WATER.firstOrNull { it.first.containsMatchIn(t) }
        val tot = Regex("(ทั้งหมด|รวม|อยู่|มี)\\s*$N\\s*คน").find(t)
        val identified = (elders ?: 0) + (children ?: 0)
        var total: Int? = null
        var estimate = false
        if (tot != null) total = ThaiNumbers.parse(tot.groupValues[2])
        else if (identified > 0) { total = identified + 1; estimate = true } // + ผู้พูด
        val lm = Regex("(ตรงข้าม|ข้างๆ|ข้าง|ใกล้|หน้า|หลัง|ติดกับ)\\s*([^\\s,.]{2,30})").find(t)?.value
        val house = Regex("บ้าน(สี[^\\s,.]{1,10}|[^\\s,.]*ชั้น[^\\s,.]{0,6})").find(t)?.value
        return IncidentDraft(
            elders = elders, children = children, bedridden = bed, cannotSelfHelp = cant,
            diseases = diseases, totalPeople = total, totalIsEstimate = estimate,
            water = water?.second, waterLabel = water?.third ?: "",
            landmark = listOfNotNull(house, lm).joinToString(" · "), source = "keyword",
        )
    }
}

/** ระดับ C: ลบชื่อ เบอร์ บ้านเลขที่ ซอย หมู่ ก่อนส่งให้ AI คลาวด์ */
object PiiScrubber {
    private const val D = "[0-9๐-๙]"
    fun scrub(text: String): String = text
        .replace(Regex("$D{1}[\\s-]?$D{4}[\\s-]?$D{5}[\\s-]?$D{2}[\\s-]?$D"), "[เลขบัตร]")          // เลขบัตร 13 หลัก
        .replace(Regex("(\\+66|0|๐)[\\s-]?$D{1,2}[\\s-]?$D{3}[\\s-]?$D{3,4}"), "[เบอร์]")
        .replace(Regex("$D{9,}"), "[ตัวเลข]")
        .replace(Regex("(ถนน|ถ\\.|ตำบล|ต\\.|แขวง|อำเภอ|อ\\.|เขต|หมู่บ้าน|ซอย|ซ\\.)\\s*[^\\s,]+"), "[ที่อยู่]")
        .replace(Regex("บ้าน\\s*$D+(/$D+)?"), "[บ้านเลขที่]")
        .replace(Regex("(บ้านเลขที่|เลขที่)\\s*[0-9๐-๙/-]+"), "[บ้านเลขที่]")
        .replace(Regex("(ซอย|ซ\\.)\\s*[^\\s,]+"), "[ซอย]")
        .replace(Regex("(หมู่|ม\\.)\\s*[0-9๐-๙]+"), "[หมู่]")
        .replace(Regex("(ชื่อ|นางสาว|นาง|นาย|ด\\.ช\\.|ด\\.ญ\\.|คุณ)\\s*[ก-๙A-Za-z]+"), "[ชื่อ]")
}
