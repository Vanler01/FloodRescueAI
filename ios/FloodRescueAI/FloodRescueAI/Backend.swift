import Foundation
import Security

/// Firebase over REST only (no SDK): anonymous sign-in + Realtime Database `.json?auth=`.
/// Paths mirror web/src/backend.js: /rescuers/{cell}/{keyId} · /incidents/{cell}/{id} · /status/{id}/{push} · /familyInbox/{keyId}/{id}
actor Backend {
    struct Failure: LocalizedError { var errorDescription: String? }

    private var token: String?
    private var uidValue: String?
    private var tokenAt = Date.distantPast
    private let session: URLSession

    init() {
        let c = URLSessionConfiguration.ephemeral
        c.timeoutIntervalForRequest = 15
        session = URLSession(configuration: c)
    }

    // MARK: auth
    func uid() async throws -> String {
        if let u = uidValue, Date().timeIntervalSince(tokenAt) < 50 * 60 { return u }
        let base = Config.useEmulator
            ? "http://\(Config.emulatorHost):9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=\(Config.emulatorApiKey)"
            : "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=\(Config.apiKey)"
        var req = URLRequest(url: URL(string: base)!)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = Data(#"{"returnSecureToken":true}"#.utf8)
        let (data, resp) = try await session.data(for: req)
        guard (resp as? HTTPURLResponse)?.statusCode == 200,
              let j = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let t = j["idToken"] as? String, let u = j["localId"] as? String else { throw Failure(errorDescription: "sign-in failed") }
        token = t; uidValue = u; tokenAt = Date()
        return u
    }

    // MARK: RTDB REST
    private func url(_ path: String) async throws -> URL {
        _ = try await uid()
        let root: String, ns: String
        if Config.useEmulator { root = "http://\(Config.emulatorHost):9000"; ns = "ns=\(Config.emulatorDatabaseNS)&" }
        else { root = Config.databaseURL; ns = "" }
        let enc = path.split(separator: "/").map { $0.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? String($0) }.joined(separator: "/")
        return URL(string: "\(root)/\(enc).json?\(ns)auth=\(token ?? "")")!
    }

    @discardableResult
    private func call(_ method: String, _ path: String, body: Any? = nil) async throws -> Any? {
        var req = URLRequest(url: try await url(path))
        req.httpMethod = method
        if let body {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = try JSONSerialization.data(withJSONObject: body, options: [.fragmentsAllowed])
        }
        let (data, resp) = try await session.data(for: req)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(code) else { throw Failure(errorDescription: "HTTP \(code)") }
        return try? JSONSerialization.jsonObject(with: data, options: [.fragmentsAllowed])
    }

    func get(_ path: String) async throws -> Any? { try await call("GET", path) }

    // MARK: domain calls
    func findRescuers(cell: String) async -> [PublicKey] {
        let now = Date().timeIntervalSince1970 * 1000
        var out: [(PublicKey, Double)] = []
        for c in Geohash.neighbors9(cell) {
            guard let m = try? await get("rescuers/\(c)") as? [String: Any] else { continue }
            for v in m.values {
                guard let o = v as? [String: Any], let k = o["keyId"] as? String, let p = o["pub"] as? String else { continue }
                let seen = (o["seenAt"] as? NSNumber)?.doubleValue ?? 0
                if now - seen <= 30 * 60_000 { out.append((PublicKey(keyId: k, pub: p), seen)) }
            }
        }
        var uniq: [PublicKey] = []
        for (k, _) in out.sorted(by: { $0.1 > $1.1 }) where !uniq.contains(where: { $0.keyId == k.keyId }) { uniq.append(k) }
        return Array(uniq.prefix(30))
    }

    func archivePublicKey() async -> PublicKey? {
        guard let o = try? await get("config/archivePub") as? [String: Any], let p = o["pub"] as? String else { return nil }
        return PublicKey(keyId: "archive-v1", pub: p)
    }

    func publishIncident(_ inc: BuiltIncident, familyKeyIds: [String]) async throws {
        let me = try await uid()
        let env = inc.envelope(owner: me)
        var updates: [String: Any] = [:]
        if !inc.cell.isEmpty { updates["incidents/\(inc.cell)/\(inc.id)"] = env }
        for k in familyKeyIds where k.rangeOfCharacter(from: CharacterSet(charactersIn: ".#$[]/")) == nil { updates["familyInbox/\(k)/\(inc.id)"] = env }
        if updates.isEmpty { throw Failure(errorDescription: "no destination") }
        // ข้อ d: จองความเป็นเจ้าของสถานะในการเขียนครั้งเดียวกัน
        updates["status/\(inc.id)/_meta"] = ["owner": me, "closedAt": NSNull(), "expiresAt": inc.expiresAt] as [String: Any]
        try await call("PATCH", "", body: updates)
    }

    func markStatus(id: String, closedAt: Int64?, expiresAt: Int64) async throws {
        let me = try await uid()
        let meta: [String: Any] = ["owner": me, "closedAt": closedAt.map { $0 as Any } ?? NSNull(), "expiresAt": expiresAt]
        try await call("PATCH", "", body: ["status/\(id)/_meta": meta])
    }

    func postStatus(id: String, sealed: Sealed) async throws {
        let me = try await uid()
        try await call("POST", "status/\(id)", body: ["recipients": sealed.recipients, "iv": sealed.iv, "ct": sealed.ct, "owner": me])
    }

    func observeStatusOnce(id: String) async -> [Sealed] {
        guard let m = try? await get("status/\(id)") as? [String: Any] else { return [] }
        return m.compactMap { (k, v) -> Sealed? in
            guard k != "_meta", let o = v as? [String: Any], let r = o["recipients"] as? [String: String],
                  let iv = o["iv"] as? String, let ct = o["ct"] as? String else { return nil }
            return Sealed(recipients: r, iv: iv, ct: ct)
        }
    }

    func closeIncident(cell: String, id: String) async throws {
        guard !cell.isEmpty else { return }
        try await call("DELETE", "incidents/\(cell)/\(id)")
    }

    // MARK: anonymous usage statistics (/online/{sid}) — fields p,v,l,z?,t only; failures ignored silently
    private var presSid: String?
    private var presZone: String?

    /// Pure payload builder (also used by tests): zone cut to 3 chars, no other fields.
    nonisolated static func presencePayload(version: String, lang: String, zone: String?) -> [String: Any] {
        var o: [String: Any] = ["p": "ios", "v": String(version.prefix(20)), "l": String(lang.prefix(8))]
        if let z = zone?.prefix(3), z.count == 3, z.allSatisfy({ "0123456789bcdefghjkmnpqrstuvwxyz".contains($0) }) { o["z"] = String(z) }
        o["t"] = [".sv": "timestamp"]
        return o
    }
    nonisolated static func newSid() -> String {
        var b = [UInt8](repeating: 0, count: 10)
        _ = SecRandomCopyBytes(kSecRandomDefault, b.count, &b)
        return b.map { String(format: "%02x", $0) }.joined()
    }

    /// Foreground (and every 5 min while foreground): PUT. The sid is new per app launch and never stored.
    func presencePut(version: String, lang: String) async {
        if presSid == nil { presSid = Backend.newSid() }
        guard let sid = presSid else { return }
        _ = try? await call("PUT", "online/\(sid)", body: Backend.presencePayload(version: version, lang: lang, zone: presZone))
    }
    /// Only called when the app already has a location fix (never requests permission).
    func presenceSetZone(_ geohash: String) { presZone = String(geohash.prefix(3)) }
    /// Background: DELETE (no onDisconnect over REST; stale entries are removed by retention after 24 h).
    func presenceStop() async {
        guard let sid = presSid else { return }
        _ = try? await call("DELETE", "online/\(sid)")
    }
}
