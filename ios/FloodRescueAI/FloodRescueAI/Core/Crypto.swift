import Foundation
import CryptoKit

/// Public half of a key pair: `keyId` + raw 32-byte X25519 public key (base64).
struct PublicKey: Codable, Equatable {
    var keyId: String
    var pub: String
}

/// Key pair kept on the device (privRaw never leaves it).
struct Identity: Codable, Equatable {
    var keyId: String
    var pub: String
    var privRaw: String
    var publicKey: PublicKey { PublicKey(keyId: keyId, pub: pub) }
}

/// Envelope `sealed` object: { recipients: {keyId: b64(enc‖ct)}, iv, ct } — identical to frcore.js / CryptoBox.kt (envelope v2).
struct Sealed: Codable, Equatable {
    var recipients: [String: String]
    var iv: String
    var ct: String
}

/// HPKE RFC 9180 base mode, X25519-HKDF-SHA256 / HKDF-SHA256 / AES-256-GCM, info = recipient keyId.
enum FRCrypto {
    static let suiteName = "hpke-rfc9180-x25519-sha256-aes256gcm-raw"
    static let envVersion = 2
    static let caseTTLms: Int64 = 24 * 3600 * 1000
    static let suite = HPKE.Ciphersuite(kem: .Curve25519_HKDF_SHA256, kdf: .HKDF_SHA256, aead: .AES_GCM_256)

    /// base64(SHA-256(pub)) → only [A-Za-z0-9] → first 10
    static func keyId(of raw: Data) -> String {
        let h = Data(SHA256.hash(data: raw)).base64EncodedString()
        return String(h.filter { $0.isASCII && ($0.isLetter || $0.isNumber) }.prefix(10))
    }

    static func newIdentity() -> Identity {
        let sk = Curve25519.KeyAgreement.PrivateKey()
        let pub = sk.publicKey.rawRepresentation
        return Identity(keyId: keyId(of: pub), pub: pub.base64EncodedString(), privRaw: sk.rawRepresentation.base64EncodedString())
    }

    static func isValid(_ k: PublicKey) -> Bool {
        guard let raw = Data(base64Encoded: k.pub), raw.count == 32 else { return false }
        return keyId(of: raw) == k.keyId
    }

    static func newDek() -> Data { Data((0..<32).map { _ in UInt8.random(in: 0...255) }) }

    static func wrap(_ dek: Data, for key: PublicKey) throws -> String {
        guard let raw = Data(base64Encoded: key.pub) else { throw CryptoError.badKey }
        let pk = try Curve25519.KeyAgreement.PublicKey(rawRepresentation: raw)
        var sender = try HPKE.Sender(recipientKey: pk, ciphersuite: suite, info: Data(key.keyId.utf8))
        let ct = try sender.seal(dek)
        return (sender.encapsulatedKey + ct).base64EncodedString()
    }

    static func unwrap(_ wrapped: String, with id: Identity) throws -> Data {
        guard let all = Data(base64Encoded: wrapped), all.count > 32, let privRaw = Data(base64Encoded: id.privRaw) else { throw CryptoError.badKey }
        let enc = all.prefix(32), ct = all.dropFirst(32)
        let sk = try Curve25519.KeyAgreement.PrivateKey(rawRepresentation: privRaw)
        var rcp = try HPKE.Recipient(privateKey: sk, ciphersuite: suite, info: Data(id.keyId.utf8), encapsulatedKey: Data(enc))
        return try rcp.open(Data(ct))
    }

    /// Recipients whose key is bad are skipped (same as web/Android).
    static func seal(_ plaintext: Data, dek: Data = newDek(), recipients: [PublicKey], iv: Data? = nil) throws -> Sealed {
        let nonceData = iv ?? Data((0..<12).map { _ in UInt8.random(in: 0...255) })
        let box = try AES.GCM.seal(plaintext, using: SymmetricKey(data: dek), nonce: AES.GCM.Nonce(data: nonceData))
        var map: [String: String] = [:]
        for r in recipients { if let w = try? wrap(dek, for: r) { map[r.keyId] = w } }
        return Sealed(recipients: map, iv: nonceData.base64EncodedString(), ct: (box.ciphertext + box.tag).base64EncodedString())
    }

    static func seal(_ text: String, recipients: [PublicKey]) throws -> Sealed { try seal(Data(text.utf8), recipients: recipients) }

    /// nil when we are not a recipient or the envelope was tampered with.
    static func open(_ s: Sealed, with id: Identity) -> String? {
        guard let w = s.recipients[id.keyId], let dek = try? unwrap(w, with: id),
              let iv = Data(base64Encoded: s.iv), let all = Data(base64Encoded: s.ct), all.count >= 16 else { return nil }
        do {
            let box = try AES.GCM.SealedBox(nonce: AES.GCM.Nonce(data: iv), ciphertext: all.dropLast(16), tag: all.suffix(16))
            return String(data: try AES.GCM.open(box, using: SymmetricKey(data: dek)), encoding: .utf8)
        } catch { return nil }
    }

    enum CryptoError: Error { case badKey }
}
