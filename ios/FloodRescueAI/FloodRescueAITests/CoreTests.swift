import XCTest
@testable import FloodRescueAI

/// Vectors are read by path from web/test/vectors (shared with web + Android tests).
enum Vectors {
    static let dir: URL = URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        .appendingPathComponent("web/test/vectors")
    static func json(_ name: String) throws -> [String: Any] {
        try JSONSerialization.jsonObject(with: Data(contentsOf: dir.appendingPathComponent(name))) as! [String: Any]
    }
}

final class CryptoInteropTests: XCTestCase {
    func identity() throws -> Identity {
        let j = try Vectors.json("test_identity.json")
        return Identity(keyId: j["keyId"] as! String, pub: j["pub"] as! String, privRaw: j["privRaw"] as! String)
    }

    func testKeyIdMatchesWeb() throws {
        let id = try identity()
        XCTAssertEqual(FRCrypto.keyId(of: Data(base64Encoded: id.pub)!), id.keyId)
        XCTAssertTrue(FRCrypto.isValid(id.publicKey))
    }

    func testOpensEnvelopeSealedByWeb() throws {
        let j = try Vectors.json("node_sealed.json")
        let s = Sealed(recipients: j["recipients"] as! [String: String], iv: j["iv"] as! String, ct: j["ct"] as! String)
        let text = FRCrypto.open(s, with: try identity())
        XCTAssertNotNil(text)
        XCTAssertTrue(text!.contains("จากเว็บ"), "got: \(text ?? "nil")")
    }

    func testRoundTrip() throws {
        let a = FRCrypto.newIdentity(), b = FRCrypto.newIdentity(), c = FRCrypto.newIdentity()
        XCTAssertTrue(FRCrypto.isValid(a.publicKey))
        let s = try FRCrypto.seal("สวัสดี SOS 🌊", recipients: [a.publicKey, b.publicKey])
        XCTAssertEqual(FRCrypto.open(s, with: a), "สวัสดี SOS 🌊")
        XCTAssertEqual(FRCrypto.open(s, with: b), "สวัสดี SOS 🌊")
        XCTAssertNil(FRCrypto.open(s, with: c))
    }

    func testTamperedEnvelopeRejected() throws {
        let a = FRCrypto.newIdentity()
        var s = try FRCrypto.seal("x", recipients: [a.publicKey])
        var ct = Data(base64Encoded: s.ct)!; ct[0] ^= 1; s.ct = ct.base64EncodedString()
        XCTAssertNil(FRCrypto.open(s, with: a))
    }

    func testBuildIncidentOpensWithRescuerKey() throws {
        let rescuer = FRCrypto.newIdentity()
        var d = Extractor.keywordExtract("ยายติดเตียง น้ำถึงเอว")
        d = Extractor.validate(d)
        let inc = try IncidentBuilder.build(draft: d, lat: 7.00862, lng: 100.47471, rescuers: [rescuer.publicKey], family: [])
        XCTAssertEqual(inc.cell.count, 5)
        XCTAssertEqual(inc.triage.priority, "CRITICAL")
        let pt = FRCrypto.open(inc.sealed, with: rescuer)!
        let j = try JSONSerialization.jsonObject(with: Data(pt.utf8)) as! [String: Any]
        XCTAssertEqual(j["priority"] as? String, "CRITICAL")
        XCTAssertEqual((j["reply"] as! [[String: String]]).first?["keyId"], inc.casePub.keyId)
        // the case key itself can open the envelope's status replies
        let st = try FRCrypto.seal(#"{"status":"ACCEPTED"}"#, recipients: [inc.caseKey.publicKey])
        XCTAssertEqual(FRCrypto.open(st, with: inc.caseKey), #"{"status":"ACCEPTED"}"#)
    }
}

final class GeohashTests: XCTestCase {
    func testKnownHash() {
        XCTAssertEqual(Geohash.encode(lat: 57.64911, lng: 10.40744, precision: 11), "u4pruydqqvj")
        XCTAssertEqual(Geohash.encode(lat: 7.00862, lng: 100.47471).count, 5)
    }
    func testNeighbors() {
        let h = Geohash.encode(lat: 7.00862, lng: 100.47471)
        let n = Geohash.neighbors9(h)
        XCTAssertEqual(n.count, 9); XCTAssertTrue(n.contains(h))
    }
}

final class TriageVectorTests: XCTestCase {
    func draftFor(_ c: [String: Any]) -> Draft {
        var d = Extractor.validate(Extractor.keywordExtract(c["text"] as! String))
        let f = c["form"] as? [String: Any] ?? [:]
        if f["noVulnerable"] as? Bool == true { d = Extractor.applyNoVulnerable(d) }
        func i(_ k: String) -> Int?? { f[k] == nil ? nil : .some(f[k] as? Int) }
        if let v = i("elders") { d.elders = v }
        if let v = i("children") { d.children = v }
        if let v = i("bedridden") { d.bedridden = v }
        if let v = i("cannotSelfHelp") { d.cannotSelfHelp = v }
        if let v = i("totalPeople") { d.totalPeople = v }
        if let dz = f["diseases"] as? [String] { d.diseases = dz }
        if let hz = f["hazards"] as? [String] { for h in hz where !d.hazards.contains(h) { d.hazards.append(h) } }
        return Extractor.validate(d)
    }

    func nn(_ v: Int?) -> Any { v.map { $0 as Any } ?? NSNull() }

    func testAllSharedVectors() throws {
        let cases = try Vectors.json("triage_v3.json")["cases"] as! [[String: Any]]
        XCTAssertGreaterThanOrEqual(cases.count, 20)
        var fails: [String] = []
        for c in cases {
            let d = draftFor(c), t = Triage.evaluate(d)
            let got: [String: Any] = [
                "priority": t.priority, "score": t.score, "incomplete": t.incomplete,
                "elders": nn(d.elders), "children": nn(d.children),
                "totalPeople": nn(d.totalPeople), "water": nn(d.water),
                "situations": d.hazards.filter { Hazards.situations.contains($0) }]
            for (k, want) in c["expect"] as! [String: Any] {
                if !((got[k] as AnyObject).isEqual(want)) { fails.append("\(c["id"]!): \(k)=\(got[k] ?? "nil") want \(want)") }
            }
        }
        XCTAssertEqual(fails.joined(separator: "\n"), "")
    }

    func testEachVectorIndividually() throws {
        // makes the per-case count visible in the test log
        let cases = try Vectors.json("triage_v3.json")["cases"] as! [[String: Any]]
        print("TRIAGE_VECTOR_CASES=\(cases.count)")
        XCTAssertEqual(cases.count, 28)
    }

    func testPolicyDefaults() {
        let t = Triage.evaluate(Extractor.validate(Draft()))
        XCTAssertEqual(t.priority, "HIGH"); XCTAssertTrue(t.incomplete)
    }
}

/// BR-013 — iOS mapping matches plan.md §7.2 and the SOS AHAP ships in the app
final class HapticsTests: XCTestCase {
    func testMapping() {
        XCTAssertEqual(Haptics.plan(.selection), .selection)
        XCTAssertEqual(Haptics.plan(.success), .notification(.success))
        XCTAssertEqual(Haptics.plan(.warning), .notification(.warning))
        XCTAssertEqual(Haptics.plan(.error), .notification(.error))
        XCTAssertEqual(Haptics.plan(.sosPress), .ahap("sos_hold", fallback: .heavy))
    }

    func testSosAhapInBundle() throws {
        let url = try XCTUnwrap(Bundle(for: AppModel.self).url(forResource: "sos_hold", withExtension: "ahap"))
        let j = try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any]
        XCTAssertEqual((j?["Pattern"] as? [Any])?.count, 3)
    }
}
