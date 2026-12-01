import Foundation

// Port of web/src/frcore.js (keywordExtract + triage v3) — must give identical results (shared vectors: triage_v3.json).

struct Draft: Equatable {
    var elders: Int? = nil
    var children: Int? = nil
    var bedridden: Int? = nil
    var cannotSelfHelp: Int? = nil
    var diseases: [String] = []
    var totalPeople: Int? = nil
    var totalIsEstimate = false
    var water: Int? = nil
    var waterLabel = ""
    var landmark = ""
    var source = "manual"
    var hazards: [String] = []

    /// JSON object as written into the sealed payload (same field names as Kotlin/JS)
    var json: [String: Any] {
        func v(_ i: Int?) -> Any { i.map { $0 as Any } ?? NSNull() }
        return ["elders": v(elders), "children": v(children), "bedridden": v(bedridden), "cannotSelfHelp": v(cannotSelfHelp),
                "diseases": diseases, "totalPeople": v(totalPeople), "totalIsEstimate": totalIsEstimate,
                "water": v(water), "waterLabel": waterLabel, "landmark": landmark, "source": source, "hazards": hazards]
    }
}

enum Hazards {
    static let buttons = ["medical", "electric", "snake", "pet"]
    static let situations = ["vehicle", "trapped", "rising", "unsafe", "safe"]
    static let diseaseUnspecifiedTh = "โรคประจำตัว (ไม่ระบุ)"   // data value (always Thai, like Android/web)
}

struct TriageResult {
    var priority: String          // CRITICAL / HIGH / MEDIUM / NORMAL
    var score: Int
    var total: Int
    var incomplete: Bool
    var equipment: [String]
    var equipmentKeys: [(k: String, v: [String: String])]
    var color: UInt32 {
        switch priority { case "CRITICAL": return 0xD32F2F; case "HIGH": return 0xF57C00; case "MEDIUM": return 0xFBC02D; default: return 0x388E3C }
    }
    var level: Int { ["NORMAL": 1, "MEDIUM": 2, "HIGH": 3, "CRITICAL": 4][priority] ?? 1 }
}

// MARK: regex helpers (NSRegularExpression = ICU, same dialect as the JS regexes used here)
private enum Rx {
    nonisolated(unsafe) static var cache: [String: NSRegularExpression] = [:]
    static let lock = NSLock()
    static func re(_ p: String) -> NSRegularExpression {
        lock.lock(); defer { lock.unlock() }
        if let r = cache[p] { return r }
        let r = try! NSRegularExpression(pattern: p)
        cache[p] = r; return r
    }
    static func test(_ p: String, _ s: String) -> Bool {
        re(p).firstMatch(in: s, range: NSRange(location: 0, length: (s as NSString).length)) != nil
    }
    static func groups(_ m: NSTextCheckingResult, _ ns: NSString) -> [String?] {
        (0..<m.numberOfRanges).map { let r = m.range(at: $0); return r.location == NSNotFound ? nil : ns.substring(with: r) }
    }
    static func first(_ p: String, _ s: String) -> [String?]? {
        let ns = s as NSString
        guard let m = re(p).firstMatch(in: s, range: NSRange(location: 0, length: ns.length)) else { return nil }
        return groups(m, ns)
    }
    static func all(_ p: String, _ s: String) -> [[String?]] {
        let ns = s as NSString
        return re(p).matches(in: s, range: NSRange(location: 0, length: ns.length)).map { groups($0, ns) }
    }
    /// JS `s.replace(re, m => ' '.repeat(m.length))` + callback with the groups
    static func blank(_ p: String, _ s: String, _ cb: ([String?]) -> Void) -> String {
        let ns = s as NSString
        let ms = re(p).matches(in: s, range: NSRange(location: 0, length: ns.length))
        var out = ""; var pos = 0
        for m in ms {
            out += ns.substring(with: NSRange(location: pos, length: m.range.location - pos))
            out += String(repeating: " ", count: m.range.length)
            pos = m.range.location + m.range.length
            cb(groups(m, ns))
        }
        out += ns.substring(from: pos)
        return out
    }
}

enum Extractor {
    static let numRE = "([0-9๐-๙]+|หนึ่ง|สอง|สาม|สี่|ห้า|หก|เจ็ด|แปด|เก้า|สิบ)"
    static let thaiNum: [String: Int] = ["หนึ่ง": 1, "สอง": 2, "สาม": 3, "สี่": 4, "ห้า": 5, "หก": 6, "เจ็ด": 7, "แปด": 8, "เก้า": 9, "สิบ": 10]

    static func toNum(_ s: String?) -> Int? {
        guard let s else { return nil }
        if let n = thaiNum[s] { return n }
        var d = ""
        for u in s.unicodeScalars {
            if (0x0E50...0x0E59).contains(u.value) { d += String(u.value - 0x0E50) } else { d.unicodeScalars.append(u) }
        }
        // JS parseInt: leading digits only
        let digits = d.prefix { $0.isASCII && $0.isNumber }
        return Int(digits)
    }

    static let elderWords = ["ผู้สูงอายุ", "คนแก่", "คนชรา", "ผู้เฒ่า", "ยาย", "ย่า", "ปู่", "ทวด", "ตา(?![มยกงนบดลวหสค])"]
    static let childWords = ["ทารก", "เด็กอ่อน", "เด็กเล็ก", "ลูกอ่อน", "ลูกเล็ก", "เด็ก", "ลูก", "หลาน"]
    static let bedriddenRE = "ติดเตียง|อัมพาต|ลุกไม่ได้|ลุกไม่ไหว"
    static let cannotRE = "เดินไม่ได้|เดินไม่ไหว|ช่วยตัวเองไม่ได้|รถเข็น|พิการ|ขาหัก|บาดเจ็บ|ตาบอด|หมดสติ|ไม่รู้สึกตัว|หายใจไม่ออก|(?<!ปลั๊ก|ไฟ|รถ|บ้าน|ของ|ถนน|นา|สวน)จมน้ำ"
    static let diseases: [(String, String)] = [
        ("เบาหวาน", "เบาหวาน"), ("ความดัน", "ความดัน"), ("หัวใจ", "โรคหัวใจ"), ("ฟอกไต", "ฟอกไต"),
        ("หอบหืด|หอบ", "หอบหืด"), ("มะเร็ง", "มะเร็ง"), ("ลมชัก", "ลมชัก"), ("ตั้งครรภ์|ท้องแก่|คนท้อง", "ตั้งครรภ์"),
        ("ออกซิเจน", "ต้องใช้ออกซิเจน"), ("ไตวาย|โรคไต", "โรคไต")]
    static let water: [(String, Int, String)] = [
        ("หลังคา", 5, "ถึงหลังคา"), (#"ชั้น\s*(2|สอง)|ชั้นบน"#, 4, "ท่วมชั้นล่างมิด"), ("ถึงคอ|ระดับคอ", 4, "ถึงคอ"),
        ("ถึงอก|ระดับอก|(?<![ก-ฮ])อก", 4, "ถึงอก"), ("เอว", 3, "ถึงเอว"), ("เข่า", 2, "ถึงเข่า"), ("ข้อเท้า|ตาตุ่ม", 1, "ถึงข้อเท้า")]
    static let elderPairs = ["ตายาย", "ยายตา", "ปู่ย่า", "ย่าปู่"]
    static let situationRE: [(String, String)] = [
        ("vehicle", "ในรถ|รถจม|รถติดน้ำ|รถลอย|ออกจากรถ"),
        ("trapped", "ติดอยู่|ติดค้าง|ติดในรถ|ออกไม่ได้|ออกจากบ้านไม่ได้|ออกจากรถไม่ได้|หนีไม่ได้|หนีไม่ทัน"),
        ("rising", "น้ำขึ้นเร็ว|น้ำขึ้นเรื่อย|น้ำยังขึ้น|น้ำขึ้นสูงขึ้น|น้ำไหลแรง|กระแสน้ำแรง|น้ำเชี่ยว"),
        ("unsafe", "ไม่ปลอดภัย|อยู่ไม่ได้|อยู่ไม่ไหว"),
        ("safe", "(?<!ไม่)ปลอดภัย|ยังอยู่ได้|ยังไหว|ไม่ด่วน|รอได้")]
    static let animalTrap = "(หมา|แมว|สุนัข|วัว|ควาย|ไก่|เป็ด|สัตว์เลี้ยง)[^\\s]{0,15}(ติดอยู่|ติดค้าง)[^\\s]*"

    static func withoutAnimalTrap(_ t: String) -> String { Rx.blank(animalTrap, t) { _ in } }

    static func situations(_ t: String) -> [String] {
        let found = situationRE.filter { Rx.test($0.1, t) }.map { $0.0 }
        return found.contains("unsafe") ? found.filter { $0 != "safe" } : found
    }

    static func countGroup(_ text: String, _ words: [String], unit: Int = 1) -> (count: Int, matched: Bool) {
        var count = 0, matched = false, used = text
        for w in words {
            let after = "(\(w))\\s*\(numRE)\\s*(คน)?(?!\\s*(ขวบ|ปี|เดือน))"
            let before = "\(numRE)\\s*(คน)?\\s*(\(w))"
            used = Rx.blank(after, used) { g in let n = toNum(g[2]) ?? 0; count += n == 0 ? 1 : n; matched = true }
            used = Rx.blank(before, used) { g in let n = toNum(g[1]) ?? 0; count += n == 0 ? 1 : n; matched = true }
            used = Rx.blank(w, used) { _ in count += unit; matched = true }
        }
        return (count, matched)
    }

    static func countElders(_ text: String) -> (count: Int, matched: Bool) {
        let pairs = countGroup(text, elderPairs, unit: 2)
        var rest = text
        for w in elderPairs { rest = Rx.blank("\(w)(\\s*\(numRE)\\s*(คน)?)?", rest) { _ in } }
        let singles = countGroup(rest, elderWords)
        return (pairs.count + singles.count, pairs.matched || singles.matched)
    }

    static func keywordExtract(_ text: String) -> Draft {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        var d = Draft(source: "keyword")
        if t.isEmpty { return d }
        let e = countElders(t); if e.matched { d.elders = e.count }
        let c = countGroup(t, childWords); if c.matched { d.children = c.count }
        if Rx.test(bedriddenRE, t) {
            let m = Rx.first("\(numRE)\\s*คน\\s*ติดเตียง", t)
            d.bedridden = max(1, m.flatMap { toNum($0[1]) } ?? 0)
        } else { d.bedridden = 0 }
        d.cannotSelfHelp = Rx.test(cannotRE, t) ? 1 : 0
        for (re, label) in diseases where Rx.test(re, t) && !d.diseases.contains(label) { d.diseases.append(label) }
        let tp = withoutAnimalTrap(t)
        for (re, lvl, label) in water where Rx.test(re, tp) { d.water = lvl; d.waterLabel = label; break }
        let tot = Rx.first("(ทั้งหมด|รวม|อยู่|มี)\\s*\(numRE)\\s*คน", t)
        let identified = (d.elders ?? 0) + (d.children ?? 0)
        let loose = Rx.all("\(numRE)\\s*คน", t).compactMap { toNum($0[1]) }
        if let tot { d.totalPeople = toNum(tot[2]) }
        else if !loose.isEmpty { d.totalPeople = max(loose.max()!, identified); d.totalIsEstimate = true }
        else if identified > 0 { d.totalPeople = identified + 1; d.totalIsEstimate = true }
        let lm = Rx.first("(ตรงข้าม|ข้างๆ|ข้าง|ใกล้|หน้า|หลัง|ติดกับ)\\s*([^\\s,.]{2,30})", t)
        let house = Rx.first("บ้าน(สี[^\\s,.]{1,10}|[^\\s,.]*ชั้น[^\\s,.]{0,6})", t)
        d.landmark = [house?[0], lm?[0]].compactMap { $0 }.joined(separator: " · ")
        d.hazards = situations(tp)
        return d
    }

    /// JS validateDraft
    static func validate(_ d: Draft) -> Draft {
        func ok(_ v: Int?) -> Int? { if let v, (0...50).contains(v) { return v }; return nil }
        var o = d
        o.elders = ok(d.elders); o.children = ok(d.children); o.bedridden = ok(d.bedridden); o.cannotSelfHelp = ok(d.cannotSelfHelp)
        o.diseases = Array(d.diseases.prefix(10)); o.totalPeople = ok(d.totalPeople)
        if let w = d.water, (1...5).contains(w) { o.water = w } else { o.water = nil }
        o.landmark = String(d.landmark.prefix(120))
        var seen = Set<String>()
        o.hazards = d.hazards.filter { (Hazards.buttons + Hazards.situations).contains($0) && seen.insert($0).inserted }
        return o
    }

    static func applyNoVulnerable(_ d: Draft) -> Draft {
        var o = d
        o.elders = d.elders ?? 0; o.children = d.children ?? 0; o.bedridden = d.bedridden ?? 0; o.cannotSelfHelp = d.cannotSelfHelp ?? 0
        return o
    }
}

enum Triage {
    static let danger: Set<String> = ["electric", "snake", "vehicle", "trapped", "rising", "unsafe"]

    static func evaluate(_ d: Draft) -> TriageResult {
        func n(_ v: Int?) -> Int { v ?? 0 }
        let hz = Set(d.hazards)
        let bed = n(d.bedridden), cant = n(d.cannotSelfHelp), chronic = d.diseases.count
        let vulnerable = n(d.elders) + n(d.children)
        let total = max(n(d.totalPeople), bed, vulnerable, 1)
        let roof = n(d.water) >= 5
        func b(_ k: String, _ v: Int) -> Int { hz.contains(k) ? v : 0 }
        let score = bed * 100 + cant * 70 + chronic * 40 + vulnerable * 25 + total * 5 +
            b("medical", 90) + b("electric", 60) + b("snake", 50) + b("pet", 10) +
            b("vehicle", 80) + b("trapped", 60) + b("rising", 30) + b("unsafe", 30) + (roof ? 60 : 0)
        let trappedDeep = hz.contains("trapped") && (hz.contains("rising") || hz.contains("electric") || n(d.water) >= 4)
        var p: String
        if bed >= 1 || cant >= 1 || hz.contains("medical") { p = "CRITICAL" }
        else if hz.contains("vehicle") || trappedDeep || roof { p = "CRITICAL" }
        else if hz.contains("electric") || hz.contains("snake") { p = "HIGH" }
        else if hz.contains("trapped") || hz.contains("rising") || hz.contains("unsafe") { p = "HIGH" }
        else if chronic >= 1 || vulnerable >= 2 { p = "HIGH" }
        else if vulnerable == 1 || total >= 4 { p = "MEDIUM" } else { p = "NORMAL" }
        let incomplete = d.elders == nil || d.children == nil || d.bedridden == nil || d.cannotSelfHelp == nil
        let dangerous = p == "CRITICAL" || !hz.isDisjoint(with: danger) || chronic >= 1 || vulnerable >= 2
        if hz.contains("safe") && !incomplete && !dangerous { p = "NORMAL" }
        let lv = ["NORMAL": 1, "MEDIUM": 2, "HIGH": 3, "CRITICAL": 4]
        if incomplete && lv[p]! < 3 { p = "HIGH" }
        var eq: [(k: String, v: [String: String])] = [], th: [String] = []
        func add(_ text: String, _ k: String, _ v: [String: String] = [:]) { th.append(text); eq.append((k, v)) }
        add("เสื้อชูชีพ \(total) ตัว", "eq.lifejackets", ["n": String(total)])
        add("น้ำดื่มและอาหารยังชีพ", "eq.water_food")
        if bed >= 1 { add("เปลสนามเคลื่อนย้ายผู้ป่วยติดเตียง (\(bed) เตียง)", "eq.stretcher", ["n": String(bed)]); add("ทีมแพทย์ฉุกเฉิน / เรือท้องแบนขนาดใหญ่", "eq.medic_boat") }
        else if cant >= 1 { add("อุปกรณ์พยุงตัวและเจ้าหน้าที่ช่วยพยุง (\(cant) คน)", "eq.support", ["n": String(cant)]) }
        if chronic >= 1 { add("เวชภัณฑ์/ยาประจำตัว (\(d.diseases.joined(separator: ", ")))", "eq.meds", ["list": d.diseases.joined(separator: ", ")]) }
        if n(d.children) >= 1 { add("ชูชีพเด็กเล็กและนม/อาหารเด็ก", "eq.child") }
        if hz.contains("medical") { add("ทีมแพทย์ฉุกเฉิน / ชุดปฐมพยาบาล", "eq.medic") }
        if hz.contains("electric") { add("ประสานการไฟฟ้าตัดไฟก่อนลงน้ำ · ถุงมือ/รองเท้ากันไฟฟ้า", "eq.electric") }
        if hz.contains("snake") { add("ไม้หนีบงู/ทีมจับสัตว์เลื้อยคลาน · รองเท้าบูทสูง", "eq.snake") }
        if hz.contains("pet") { add("กรงหรือสายจูงสัตว์เลี้ยง", "eq.pet") }
        if hz.contains("vehicle") { add("ทีมกู้ภัยทางน้ำ/เชือกโยน · ค้อนทุบกระจกรถ", "eq.vehicle") }
        else if hz.contains("trapped") || roof { add("เรือ + เชือกโยน/ห่วงชูชีพ (ผู้ติดค้าง)", "eq.trapped") }
        return TriageResult(priority: p, score: score, total: total, incomplete: incomplete, equipment: th, equipmentKeys: eq)
    }
}
