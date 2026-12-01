import Foundation

/// Result of building an incident (same fields as frcore.js buildIncident).
struct BuiltIncident {
    var id: String
    var cell: String
    var createdAt: Int64
    var expiresAt: Int64
    var casePub: PublicKey
    var sealed: Sealed
    var caseKey: Identity
    var dek: Data
    var recipientIds: [String]
    var triage: TriageResult

    /// Envelope JSON to publish (owner added by the backend)
    func envelope(owner: String) -> [String: Any] {
        ["id": id, "cell": cell, "createdAt": createdAt, "expiresAt": expiresAt,
         "casePub": ["keyId": casePub.keyId, "pub": casePub.pub],
         "sealed": ["recipients": sealed.recipients, "iv": sealed.iv, "ct": sealed.ct],
         "closed": false, "env": FRCrypto.envVersion, "schema": "incident/1", "suite": FRCrypto.suiteName, "owner": owner]
    }
}

enum IncidentBuilder {
    static func build(draft: Draft, lat: Double?, lng: Double?, profile: [String: Any] = [:], note: String = "",
                      rescuers: [PublicKey], family: [PublicKey], archiveKey: PublicKey? = nil,
                      now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) throws -> BuiltIncident {
        let d = Extractor.validate(draft)
        let t = Triage.evaluate(d)
        let cell = (lat != nil && lng != nil) ? Geohash.encode(lat: lat!, lng: lng!, precision: 5) : ""
        let approx = cell.isEmpty ? (lat: 0.0, lng: 0.0) : { let c = Geohash.decodeCenter(cell); return (lat: c.lat, lng: c.lng) }()
        let caseKey = FRCrypto.newIdentity()
        let reply = [caseKey.publicKey] + family + (archiveKey.map { [$0] } ?? [])
        let payload: [String: Any] = [
            "draft": d.json, "priority": t.priority, "score": t.score, "incomplete": t.incomplete,
            "equipment": t.equipment, "lat": lat.map { $0 as Any } ?? NSNull(), "lng": lng.map { $0 as Any } ?? NSNull(),
            "approxLat": approx.lat, "approxLng": approx.lng, "profile": profile, "note": note, "createdAt": now,
            "reply": reply.map { ["keyId": $0.keyId, "pub": $0.pub] }]
        var recipients: [PublicKey] = []
        for r in rescuers + family + (archiveKey.map { [$0] } ?? []) where !recipients.contains(where: { $0.keyId == r.keyId }) { recipients.append(r) }
        let dek = FRCrypto.newDek()
        let json = try JSONSerialization.data(withJSONObject: payload, options: [.sortedKeys])
        let sealed = try FRCrypto.seal(json, dek: dek, recipients: recipients)
        let id = "c" + (0..<5).map { _ in String(format: "%02x", UInt8.random(in: 0...255)) }.joined()
        return BuiltIncident(id: id, cell: cell, createdAt: now, expiresAt: now + FRCrypto.caseTTLms, casePub: caseKey.publicKey,
                             sealed: sealed, caseKey: caseKey, dek: dek, recipientIds: Array(sealed.recipients.keys), triage: t)
    }
}
