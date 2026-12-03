import Foundation

/// UI strings: web/public/i18n/<code>.json is copied into the app bundle at build time (Run Script phase).
/// Lookup order: current language → th (source). `{name}` placeholders.
struct Language: Decodable, Identifiable { var code: String; var native: String; var id: String { code } }

final class Strings {
    private(set) var code: String
    private var table: [String: String] = [:]
    private var th: [String: String] = [:]
    private var en: [String: String] = [:]

    /// iOS-only strings (not in the shared catalog) — th/en, other languages fall back to en
    private static let extra: [String: [String: String]] = [
        "ios.rescuer_na": ["th": "โหมดผู้ช่วยเหลือยังไม่มีบน iOS — ใช้แอป Android หรือเว็บ", "en": "Rescuer mode is not on iOS yet — use the Android app or the web"],
        "ios.paste_link": ["th": "วางลิงก์เชื่อมของญาติ", "en": "Paste a relative's pairing link"],
        "ios.add": ["th": "เพิ่ม", "en": "Add"],
        "ios.refresh": ["th": "รีเฟรช", "en": "Refresh"],
        "ios.finish": ["th": "เสร็จสิ้น", "en": "Done"],
        "ios.sending_to": ["th": "ผู้ช่วยเหลือ {r} คน · ญาติ {f} คน", "en": "{r} rescuer(s) · {f} relative(s)"],
        "ios.haptics": ["th": "สั่นตอบสนองเมื่อกดปุ่มและแจ้งผล", "en": "Vibrate on taps and results"],
        "ios.live_triage": ["th": "ระดับที่ประเมินได้ตอนนี้", "en": "Current assessment"],
    ]

    init(code: String) {
        self.code = code
        th = Strings.load("th"); en = Strings.load("en")
        table = code == "th" ? th : code == "en" ? en : Strings.load(code)
    }

    static func load(_ code: String) -> [String: String] {
        guard let url = Bundle.main.url(forResource: code, withExtension: "json", subdirectory: "i18n"),
              let d = try? Data(contentsOf: url), let o = try? JSONDecoder().decode([String: String].self, from: d) else { return [:] }
        return o
    }

    static func languages() -> [Language] {
        guard let url = Bundle.main.url(forResource: "langs", withExtension: "json", subdirectory: "i18n"),
              let d = try? Data(contentsOf: url), let o = try? JSONDecoder().decode([Language].self, from: d) else { return [Language(code: "th", native: "ไทย"), Language(code: "en", native: "English")] }
        return o
    }

    func t(_ key: String, _ vars: [String: Any] = [:]) -> String {
        var s = table[key] ?? Strings.extra[key]?[code] ?? Strings.extra[key]?["en"] ?? en[key] ?? th[key] ?? key
        for (k, v) in vars { s = s.replacingOccurrences(of: "{\(k)}", with: "\(v)") }
        return s
    }
}
