import Foundation

/// Local persistence (UserDefaults, JSON). MVP: for production move key material to the Keychain.
struct Consent: Codable, Equatable {
    var POLICY = false, TERMS = false, LOCATION_SOS = false, ARCHIVE_90D = false, FEEDBACK_CONTACT = false
    var v = 0
    var at: Double = 0
}

struct FamilyContact: Codable, Equatable { var label: String; var keyId: String; var pub: String
    var key: PublicKey { PublicKey(keyId: keyId, pub: pub) } }

struct ActiveCase: Codable {
    var id: String, cell: String, createdAt: Int64, expiresAt: Int64
    var caseKey: Identity
    var rescuerCount: Int, familyCount: Int
    var priority: String
}

enum Store {
    static let d = UserDefaults.standard
    static func get<T: Decodable>(_ k: String, _ t: T.Type) -> T? { d.data(forKey: "fr." + k).flatMap { try? JSONDecoder().decode(T.self, from: $0) } }
    static func set<T: Encodable>(_ k: String, _ v: T?) {
        if let v, let data = try? JSONEncoder().encode(v) { d.set(data, forKey: "fr." + k) } else { d.removeObject(forKey: "fr." + k) }
    }
}
