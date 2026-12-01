import Foundation

/// Backend configuration. DEBUG builds talk to the local Firebase Emulator (127.0.0.1:9099 auth / 9000 database).
/// For a real project fill the placeholders below (Firebase console → Project settings → Your apps → Web/iOS).
/// Never commit real keys: keep them in an untracked copy of this file.
enum Config {
    #if DEBUG
    static let useEmulator = true
    #else
    static let useEmulator = false
    #endif

    // ---- emulator (same values as web/public/config.emulator.js) ----
    static let emulatorHost = "127.0.0.1"
    static let emulatorProjectId = "demo-floodrescue"
    static let emulatorApiKey = "demo-key"
    static let emulatorDatabaseNS = "demo-floodrescue-default-rtdb"
    static let fixedLocation: (lat: Double, lng: Double)? = (7.00862, 100.47471)   // emulator only: no real GPS

    // ---- real project (placeholders — never hardcode real keys here) ----
    static let apiKey = "REPLACE_WITH_API_KEY"
    static let databaseURL = "https://REPLACE-default-rtdb.asia-southeast1.firebasedatabase.app"
    /// Origin used in family pairing links `<origin>/#pair=<keyId>.<pub b64url>`
    static let webOrigin = useEmulator ? "http://127.0.0.1:5000" : "https://REPLACE.web.app"

    static let policyVersion = 2
    static let version = "0.3.0"
    static var projectLabel: String { useEmulator ? "Firebase Emulator" : databaseURL }
}
