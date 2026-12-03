import SwiftUI
import CoreLocation

enum Screen: Hashable { case lang, consent, mode, home, sos, status, family }

struct StatusEvent: Identifiable, Hashable { var id: String { "\(status)-\(at)" }; var status: String; var at: Int64; var by: String }

@MainActor
final class AppModel: NSObject, ObservableObject {
    @Published var strings: Strings
    @Published var path: [Screen] = []
    @Published var consent: Consent
    @Published var draftConsent: Consent
    @Published var fromLangFirst = false

    // SOS
    @Published var text = ""
    @Published var shortcuts = Set<String>()
    @Published var showConfirm = false
    @Published var prepared: Prepared?
    @Published var sending = false
    @Published var sendError = ""
    // case + status
    @Published var activeCase: ActiveCase?
    @Published var events: [StatusEvent] = []
    @Published var serverSaved = false
    // family
    @Published var familyKey: Identity
    @Published var contacts: [FamilyContact]
    @Published var toast = ""

    let backend = Backend()
    private let locMgr = CLLocationManager()
    private var locCont: CheckedContinuation<CLLocation?, Never>?

    struct Prepared { var draft: Draft; var triage: TriageResult; var lat: Double?; var lng: Double?; var note: String }

    override init() {
        let lang = UserDefaults.standard.string(forKey: "fr.lang")
        strings = Strings(code: lang ?? "th")
        let c = Store.get("consent", Consent.self) ?? Consent()
        consent = c; draftConsent = c
        if let k = Store.get("familyKey", Identity.self) { familyKey = k } else { let k = FRCrypto.newIdentity(); Store.set("familyKey", k); familyKey = k }
        contacts = Store.get("contacts", [FamilyContact].self) ?? []
        activeCase = Store.get("activeCase", ActiveCase.self)
        super.init()
        locMgr.delegate = self
        startPresenceWatch()
        if lang == nil { fromLangFirst = true; path = [.lang] }
        else if consent.v != Config.policyVersion { path = [.consent] } else { path = [.mode] }
        #if DEBUG
        // screenshot/demo hook: -frDemo sos | confirm  (launch argument, DEBUG builds only)
        if let demo = UserDefaults.standard.string(forKey: "frDemo") {
            var c = Consent(); c.POLICY = true; c.TERMS = true; c.LOCATION_SOS = true; c.v = Config.policyVersion
            consent = c; path = [.mode, .sos]
            text = "ยายติดเตียง น้ำถึงเอว"; shortcuts = ["elders"]
            if demo == "confirm" || demo == "send" { Task { await self.review(withText: true); if demo == "send" { await self.send() } } }
        }
        #endif
    }

    func t(_ k: String, _ v: [String: Any] = [:]) -> String { strings.t(k, v) }
    var screen: Screen { path.last ?? .mode }
    func push(_ s: Screen) { path.append(s) }
    func pop() { if path.count > 1 { path.removeLast() } }
    func replace(_ s: Screen) { path = [s] }

    // MARK: language / consent
    func setLanguage(_ code: String) {
        UserDefaults.standard.set(code, forKey: "fr.lang")
        strings = Strings(code: code)
        if fromLangFirst { fromLangFirst = false; replace(consent.v == Config.policyVersion ? .mode : .consent) } else { pop() }
    }
    var consentOK: Bool { draftConsent.POLICY && draftConsent.TERMS && draftConsent.LOCATION_SOS }
    func confirmConsent() {
        var c = draftConsent; c.v = Config.policyVersion; c.at = Date().timeIntervalSince1970 * 1000
        consent = c; Store.set("consent", c); replace(.mode)
    }

    // MARK: SOS
    var liveDraft: Draft { makeDraft(withText: true) }
    var liveTriage: TriageResult { Triage.evaluate(liveDraft) }

    func makeDraft(withText: Bool) -> Draft {
        var d = Extractor.validate(Extractor.keywordExtract(withText ? text : ""))
        if shortcuts.contains("none") { d = Extractor.applyNoVulnerable(d) }
        if shortcuts.contains("elders") { d.elders = max(d.elders ?? 0, 1) }
        if shortcuts.contains("bedridden") { d.bedridden = max(d.bedridden ?? 0, 1) }
        if shortcuts.contains("children") { d.children = max(d.children ?? 0, 1) }
        if shortcuts.contains("disease") && d.diseases.isEmpty { d.diseases = [Hazards.diseaseUnspecifiedTh] }
        d.hazards += Hazards.buttons.filter { shortcuts.contains($0) }
        return Extractor.validate(d)
    }

    func review(withText: Bool) async {
        let d = makeDraft(withText: withText)
        let pos = await locate()
        prepared = Prepared(draft: d, triage: Triage.evaluate(d), lat: pos?.0, lng: pos?.1, note: withText ? text : "")
        sendError = ""; showConfirm = true
    }

    // MARK: anonymous usage statistics — foreground: PUT now + every 5 min · background: DELETE · never blocks SOS
    private var presTimer: Task<Void, Never>?
    private func presLang() -> String { UserDefaults.standard.string(forKey: "fr.lang") ?? "th" }
    private func startPresenceWatch() {
        let nc = NotificationCenter.default
        nc.addObserver(forName: UIApplication.didBecomeActiveNotification, object: nil, queue: .main) { [weak self] _ in MainActor.assumeIsolated { self?.presenceOn() } }
        nc.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { [weak self] _ in MainActor.assumeIsolated { self?.presenceOff() } }
    }
    private func presenceOn() {
        presTimer?.cancel()
        presTimer = Task { [backend] in
            while !Task.isCancelled {
                await backend.presencePut(version: Config.version, lang: self.presLang())
                try? await Task.sleep(nanoseconds: 300_000_000_000)
            }
        }
    }
    private func presenceOff() {
        presTimer?.cancel(); presTimer = nil
        var bg = UIBackgroundTaskIdentifier.invalid
        bg = UIApplication.shared.beginBackgroundTask { UIApplication.shared.endBackgroundTask(bg) }
        Task { [backend] in await backend.presenceStop(); UIApplication.shared.endBackgroundTask(bg) }
    }

    func locate() async -> (Double, Double)? {
        let r = await locateRaw()
        if let r, presTimer != nil {
            let lang = presLang()
            Task { [backend] in
                await backend.presenceSetZone(Geohash.encode(lat: r.0, lng: r.1, precision: 3))
                await backend.presencePut(version: Config.version, lang: lang)
            }
        }
        return r
    }
    private func locateRaw() async -> (Double, Double)? {
        if Config.useEmulator, let f = Config.fixedLocation { return (f.lat, f.lng) }
        switch locMgr.authorizationStatus {
        case .notDetermined: locMgr.requestWhenInUseAuthorization(); try? await Task.sleep(nanoseconds: 1_500_000_000)
        default: break
        }
        let loc: CLLocation? = await withCheckedContinuation { cont in
            locCont = cont; locMgr.requestLocation()
            Task { try? await Task.sleep(nanoseconds: 10_000_000_000); if let c = self.locCont { self.locCont = nil; c.resume(returning: nil) } }
        }
        return loc.map { ($0.coordinate.latitude, $0.coordinate.longitude) }
    }

    func send() async {
        guard let p = prepared, !sending else { return }
        sending = true; sendError = ""; defer { sending = false }
        do {
            guard let lat = p.lat, let lng = p.lng else { Haptics.play(.warning); throw Backend.Failure(errorDescription: t("w.send.no_location")) }
            let cell = Geohash.encode(lat: lat, lng: lng)
            let rescuers = await backend.findRescuers(cell: cell)
            let archive = consent.ARCHIVE_90D ? await backend.archivePublicKey() : nil
            let family = contacts.filter { FRCrypto.isValid($0.key) }.map(\.key)
            let inc = try IncidentBuilder.build(draft: p.draft, lat: lat, lng: lng, note: p.note, rescuers: rescuers, family: family, archiveKey: archive)
            try await backend.publishIncident(inc, familyKeyIds: family.map(\.keyId))
            let ac = ActiveCase(id: inc.id, cell: cell, createdAt: inc.createdAt, expiresAt: inc.expiresAt, caseKey: inc.caseKey,
                                rescuerCount: rescuers.count, familyCount: family.count, priority: inc.triage.priority)
            activeCase = ac; Store.set("activeCase", ac)
            events = []; serverSaved = true
            text = ""; shortcuts = []; showConfirm = false
            Haptics.play(.success); push(.status)
        } catch {
            if p.lat != nil { Haptics.play(.error) }
            sendError = t("w.send.failed", ["stage": "", "err": error.localizedDescription])
        }
    }

    // MARK: status
    private var seenEvents: (id: String, n: Int)?
    func pollStatus() async {
        guard let ac = activeCase else { return }
        let list = await backend.observeStatusOnce(id: ac.id)
        var out: [StatusEvent] = []
        for s in list {
            guard let pt = FRCrypto.open(s, with: ac.caseKey), let j = try? JSONSerialization.jsonObject(with: Data(pt.utf8)) as? [String: Any],
                  let st = j["status"] as? String, let at = (j["at"] as? NSNumber)?.int64Value else { continue }
            out.append(StatusEvent(status: st, at: at, by: j["by"] as? String ?? ""))
        }
        let sorted = out.sorted { $0.at < $1.at }
        // someone accepted / is coming / arrived / rescued → success once per new event (first poll of a case only records the count)
        if let seen = seenEvents, seen.id == ac.id, sorted.count > seen.n, let last = sorted.last,
           ["ACCEPTED", "EN_ROUTE", "ARRIVED", "RESCUED"].contains(last.status) { Haptics.play(.success) }
        seenEvents = (ac.id, sorted.count)
        events = sorted
    }

    func cancelCase() async {
        guard let ac = activeCase else { return }
        let famKeys = contacts.map(\.key).filter(FRCrypto.isValid)
        let body = #"{"status":"CANCELLED","at":\#(Int64(Date().timeIntervalSince1970 * 1000)),"by":"user","note":""}"#
        do {
            let sealed = try FRCrypto.seal(body, recipients: [ac.caseKey.publicKey] + famKeys)
            try await backend.postStatus(id: ac.id, sealed: sealed)
            try await backend.closeIncident(cell: ac.cell, id: ac.id)
            try await backend.markStatus(id: ac.id, closedAt: Int64(Date().timeIntervalSince1970 * 1000), expiresAt: Int64(Date().timeIntervalSince1970 * 1000) + 24 * 3600_000)
        } catch { toast = t("w.status.close_offline") }
        await pollStatus()
    }

    func finishCase() { activeCase = nil; Store.set("activeCase", ActiveCase?.none); events = []; if path.count > 1 { pop() } }

    // MARK: family
    var pairLink: String { "\(Config.webOrigin)/#pair=\(familyKey.keyId).\(Codec.b64url(familyKey.pub))" }

    func addContact(link: String, label: String) {
        guard let r = link.range(of: "#pair=") else { toast = t("w.family.bad_qr"); return }
        let rest = String(link[r.upperBound...])
        guard let dot = rest.firstIndex(of: ".") else { toast = t("w.family.bad_qr"); return }
        let key = PublicKey(keyId: String(rest[..<dot]), pub: Codec.unb64url(String(rest[rest.index(after: dot)...])))
        guard FRCrypto.isValid(key) else { toast = t("w.family.bad_qr"); return }
        if key.keyId == familyKey.keyId { toast = t("w.family.own_qr"); return }
        let name = label.isEmpty ? t("w.family.default_label") : String(label.prefix(30))
        contacts.removeAll { $0.keyId == key.keyId }
        contacts.append(FamilyContact(label: name, keyId: key.keyId, pub: key.pub)); Store.set("contacts", contacts)
        toast = t("w.family.paired", ["label": name])
    }
    func removeContact(_ c: FamilyContact) {
        contacts.removeAll { $0 == c }; Store.set("contacts", contacts); toast = t("w.family.removed", ["label": c.label])
    }
}

extension AppModel: CLLocationManagerDelegate {
    nonisolated func locationManager(_ m: CLLocationManager, didUpdateLocations l: [CLLocation]) {
        Task { @MainActor in if let c = self.locCont { self.locCont = nil; c.resume(returning: l.last) } }
    }
    nonisolated func locationManager(_ m: CLLocationManager, didFailWithError e: Error) {
        Task { @MainActor in if let c = self.locCont { self.locCont = nil; c.resume(returning: nil) } }
    }
}
