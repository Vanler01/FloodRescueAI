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
    /**
     * v3: ปุ่ม "ไม่มีผู้สูงอายุ/เด็ก/ผู้ป่วย" — ผู้ใช้บอกเองว่าไม่มีกลุ่มเปราะบาง → ช่องที่ยังไม่ทราบเป็น 0 (ข้อมูลครบโดยผู้ใช้ ไม่ใช่เดา)
     * ช่องที่ข้อความ/ปุ่มอื่นบอกแล้วไม่เปลี่ยน · ต้องตรงกับ applyNoVulnerable() ใน web/src/frcore.js
     */
    fun withNoVulnerable() = copy(elders = elders ?: 0, children = children ?: 0, bedridden = bedridden ?: 0, cannotSelfHelp = cannotSelfHelp ?: 0)

    /** schema validation: ค่าผิดรูปแบบ → UNKNOWN */
    fun validated(): IncidentDraft {
        fun ok(v: Int?) = v?.takeIf { it in 0..50 }
        return copy(
            elders = ok(elders), children = ok(children), bedridden = ok(bedridden),
            cannotSelfHelp = ok(cannotSelfHelp), totalPeople = ok(totalPeople),
            water = water?.takeIf { it in 1..5 },
            diseases = diseases.take(10), landmark = landmark.take(120),
            hazards = hazards.filter { it in HAZARDS || it in SITUATIONS }.distinct(),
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

/**
 * v3 (2 ธ.ค. 2569): สถานการณ์ที่ตัวจับคำเจอในข้อความ (ไม่ใช่ปุ่ม) — ส่งในช่อง hazards เดียวกัน (แอปเก่ากรองทิ้งเอง)
 * ลำดับใน map = ลำดับในผลลัพธ์ · ต้องตรงกับ SITUATIONS ใน web/src/frcore.js
 */
val SITUATIONS = linkedMapOf(
    "vehicle" to "ติดอยู่ในรถ",
    "trapped" to "ติดอยู่ ออกไม่ได้",
    "rising" to "น้ำขึ้นเร็ว",
    "unsafe" to "แจ้งว่าไม่ปลอดภัย",
    "safe" to "แจ้งว่ายังปลอดภัย/รอได้",
)
/** ป้ายของทั้งปุ่มลัดและสถานการณ์ */
fun hazardLabel(id: String): String = HAZARDS[id] ?: SITUATIONS[id] ?: id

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
    /** คำคู่ = 2 คนเมื่อไม่มีตัวเลข ("ตายายสองคน" = 2 ไม่ใช่ 3) — ต้องมาก่อนคำเดี่ยว */
    private val ELDER_PAIRS = listOf("ตายาย", "ยายตา", "ปู่ย่า", "ย่าปู่")
    private val ELDERS = listOf("ผู้สูงอายุ", "คนแก่", "คนชรา", "ผู้เฒ่า", "ยาย", "ย่า", "ปู่", "ทวด", "ตา(?![มยกงนบดลวหสค])")
    private val CHILDREN = listOf("ทารก", "เด็กอ่อน", "เด็กเล็ก", "ลูกอ่อน", "ลูกเล็ก", "เด็ก", "ลูก", "หลาน")
    private val BEDRIDDEN = Regex("ติดเตียง|อัมพาต|ลุกไม่ได้|ลุกไม่ไหว")
    private val CANNOT_SELF_HELP = Regex("เดินไม่ได้|เดินไม่ไหว|ช่วยตัวเองไม่ได้|รถเข็น|พิการ|ขาหัก|บาดเจ็บ|ตาบอด|หมดสติ|ไม่รู้สึกตัว|หายใจไม่ออก|(?<!ปลั๊ก|ไฟ|รถ|บ้าน|ของ|ถนน|นา|สวน)จมน้ำ")
    private val DISEASES = listOf(
        "เบาหวาน" to "เบาหวาน", "ความดัน" to "ความดัน", "หัวใจ" to "โรคหัวใจ", "ฟอกไต" to "ฟอกไต",
        "หอบหืด|หอบ" to "หอบหืด", "มะเร็ง" to "มะเร็ง", "ลมชัก" to "ลมชัก", "ตั้งครรภ์|ท้องแก่|คนท้อง" to "ตั้งครรภ์",
        "ออกซิเจน" to "ต้องใช้ออกซิเจน", "ไตวาย|โรคไต" to "โรคไต",
    )
    private val WATER = listOf(
        Triple(Regex("หลังคา"), 5, "ถึงหลังคา"), Triple(Regex("ชั้น\\s*(2|สอง)|ชั้นบน"), 4, "ท่วมชั้นล่างมิด"),
        Triple(Regex("ถึงคอ|ระดับคอ"), 4, "ถึงคอ"), Triple(Regex("ถึงอก|ระดับอก|(?<![ก-ฮ])อก"), 4, "ถึงอก"),
        Triple(Regex("เอว"), 3, "ถึงเอว"), Triple(Regex("เข่า"), 2, "ถึงเข่า"), Triple(Regex("ข้อเท้า|ตาตุ่ม"), 1, "ถึงข้อเท้า"),
    )
    private val N = ThaiNumbers.PATTERN

    private val SITUATION_RE = listOf(
        "vehicle" to Regex("ในรถ|รถจม|รถติดน้ำ|รถลอย|ออกจากรถ"),
        "trapped" to Regex("ติดอยู่|ติดค้าง|ติดในรถ|ออกไม่ได้|ออกจากบ้านไม่ได้|ออกจากรถไม่ได้|หนีไม่ได้|หนีไม่ทัน"),
        "rising" to Regex("น้ำขึ้นเร็ว|น้ำขึ้นเรื่อย|น้ำยังขึ้น|น้ำขึ้นสูงขึ้น|น้ำไหลแรง|กระแสน้ำแรง|น้ำเชี่ยว"),
        "unsafe" to Regex("ไม่ปลอดภัย|อยู่ไม่ได้|อยู่ไม่ไหว"),
        "safe" to Regex("(?<!ไม่)ปลอดภัย|ยังอยู่ได้|ยังไหว|ไม่ด่วน|รอได้"),
    )

    /** สัตว์ติดอยู่ ("หมาสองตัวติดอยู่บนหลังคา") ไม่ใช่คนติดค้าง → ตัดวลีนี้ออกก่อนจับสถานการณ์/ระดับน้ำ */
    private val ANIMAL_TRAP = Regex("(หมา|แมว|สุนัข|วัว|ควาย|ไก่|เป็ด|สัตว์เลี้ยง)[^\\s]{0,15}(ติดอยู่|ติดค้าง)[^\\s]*")
    fun withoutAnimalTrap(t: String) = ANIMAL_TRAP.replace(t) { " ".repeat(it.value.length) }

    fun situations(t: String): List<String> {
        val found = SITUATION_RE.filter { it.second.containsMatchIn(t) }.map { it.first }
        return if ("unsafe" in found) found - "safe" else found
    }

    private fun countGroup(text: String, words: List<String>, unit: Int = 1): Int? {
        var count = 0
        var matched = false
        var used = text
        for (w in words) {
            val after = Regex("($w)\\s*$N\\s*(คน)?(?!\\s*(ขวบ|ปี|เดือน))")
            val before = Regex("$N\\s*(คน)?\\s*($w)")
            used = after.replace(used) { m -> count += ThaiNumbers.parse(m.groupValues[2]) ?: 1; matched = true; " ".repeat(m.value.length) }
            used = before.replace(used) { m -> count += ThaiNumbers.parse(m.groupValues[1]) ?: 1; matched = true; " ".repeat(m.value.length) }
            used = Regex(w).replace(used) { m -> count += unit; matched = true; " ".repeat(m.value.length) }
        }
        return if (matched) count else null
    }

    /** คำคู่ก่อน แล้วลบออกจากข้อความ ไม่ให้ "ตา"/"ยาย" นับซ้ำ */
    private fun countElders(text: String): Int? {
        val pairs = countGroup(text, ELDER_PAIRS, unit = 2)
        var rest = text
        for (w in ELDER_PAIRS) rest = rest.replace(Regex("$w(\\s*$N\\s*(คน)?)?")) { " ".repeat(it.value.length) }
        val singles = countGroup(rest, ELDERS)
        return if (pairs == null && singles == null) null else (pairs ?: 0) + (singles ?: 0)
    }

    fun extract(text: String): IncidentDraft {
        val t = text.trim()
        if (t.isEmpty()) return IncidentDraft(source = "keyword")
        val elders = countElders(t)
        val children = countGroup(t, CHILDREN)
        val bed = if (BEDRIDDEN.containsMatchIn(t)) {
            Regex("$N\\s*คน\\s*ติดเตียง").find(t)?.let { ThaiNumbers.parse(it.groupValues[1]) } ?: 1
        } else 0
        val cant = if (CANNOT_SELF_HELP.containsMatchIn(t)) 1 else 0
        val diseases = DISEASES.filter { Regex(it.first).containsMatchIn(t) }.map { it.second }.distinct()
        val tp = withoutAnimalTrap(t)
        val water = WATER.firstOrNull { it.first.containsMatchIn(tp) }
        val tot = Regex("(ทั้งหมด|รวม|อยู่|มี)\\s*$N\\s*คน").find(t)
        val identified = (elders ?: 0) + (children ?: 0)
        var total: Int? = null
        var estimate = false
        // v3: "ออกไม่ได้ 3 คน" / "สามคน" — ตัวเลขหน้า "คน" ที่ไม่ได้บอกชัดว่าทั้งหมด (ไม่นับ "3 คนติดเตียง" ซ้ำ ใช้ค่ามากสุด)
        val loose = Regex("$N\\s*คน").findAll(t).mapNotNull { ThaiNumbers.parse(it.groupValues[1]) }.maxOrNull()
        if (tot != null) total = ThaiNumbers.parse(tot.groupValues[2])
        else if (loose != null) { total = maxOf(loose, identified); estimate = true }
        else if (identified > 0) { total = identified + 1; estimate = true } // + ผู้พูด
        val lm = Regex("(ตรงข้าม|ข้างๆ|ข้าง|ใกล้|หน้า|หลัง|ติดกับ)\\s*([^\\s,.]{2,30})").find(t)?.value
        val house = Regex("บ้าน(สี[^\\s,.]{1,10}|[^\\s,.]*ชั้น[^\\s,.]{0,6})").find(t)?.value
        return IncidentDraft(
            elders = elders, children = children, bedridden = bed, cannotSelfHelp = cant,
            diseases = diseases, totalPeople = total, totalIsEstimate = estimate,
            water = water?.second, waterLabel = water?.third ?: "",
            landmark = listOfNotNull(house, lm).joinToString(" · "), source = "keyword",
            hazards = situations(tp),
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
