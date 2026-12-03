import SwiftUI
import CoreImage.CIFilterBuiltins

struct RootView: View {
    @EnvironmentObject var m: AppModel
    var body: some View {
        Group {
            switch m.screen {
            case .lang: LanguageView()
            case .consent: ConsentView()
            case .mode: ModeView()
            case .home: HomeView()
            case .sos: SOSView()
            case .status: StatusView()
            case .family: FamilyView()
            }
        }
    }
}

struct LanguageView: View {
    @EnvironmentObject var m: AppModel
    var body: some View {
        Screen_(title: m.t("lang.title"), subtitle: m.t("lang.subtitle"), color: .frBlue) {
            ForEach(Strings.languages()) { l in
                Button { m.setLanguage(l.code) } label: {
                    HStack { Text(l.native).font(.headline); Spacer()
                        if l.code == m.strings.code { Image(systemName: "checkmark.circle.fill").foregroundStyle(Color.frBlue) } }
                }.buttonStyle(.plain).card().accessibilityIdentifier("lang-\(l.code)")
            }
            if !["th", "en"].contains(m.strings.code) { Text(m.t("lang.machine_note")).font(.footnote).foregroundStyle(.secondary) }
        }
    }
}

struct ConsentView: View {
    @EnvironmentObject var m: AppModel
    var items: [(String, String, Bool, WritableKeyPath<Consent, Bool>)] {
        [("POLICY", m.t("w.consent.i_policy"), true, \.POLICY), ("TERMS", m.t("w.consent.i_terms"), true, \.TERMS),
         ("LOCATION_SOS", m.t("w.consent.i_location"), true, \.LOCATION_SOS),
         ("ARCHIVE_90D", m.t("w.consent.i_archive"), false, \.ARCHIVE_90D), ("FEEDBACK_CONTACT", m.t("w.consent.i_feedback"), false, \.FEEDBACK_CONTACT)]
    }
    var body: some View {
        Screen_(title: m.t("w.consent.title"), subtitle: m.t("w.consent.sub"), color: .frBlue, back: false,
                trailing: AnyView(Button { m.push(.lang) } label: { Image(systemName: "globe").font(.title3).foregroundStyle(.white) }.accessibilityIdentifier("open-lang"))) {
            Text("\(m.t("w.consent.emergency"))  ☎ \(m.t("common.call1669"))").font(.callout.bold()).card()
            VStack(alignment: .leading, spacing: 6) {
                Text(m.t("w.consent.summary")).font(.headline)
                ForEach(1...4, id: \.self) { i in Text("\(i). " + m.t("w.consent.s\(i)")).font(.footnote) }
            }.card()
            ForEach(items, id: \.0) { it in
                Toggle(isOn: Binding(get: { m.draftConsent[keyPath: it.3] }, set: { m.draftConsent[keyPath: it.3] = $0 })) {
                    Text(it.1) + (it.2 ? Text("  \(m.t("w.consent.required"))").font(.caption).foregroundColor(.red) : Text(""))
                }.card().accessibilityIdentifier("consent-\(it.0)")
            }
            Button { m.confirmConsent() } label: { Text(m.t("w.consent.confirm")).action(.frBlue, enabled: m.consentOK) }
                .disabled(!m.consentOK).accessibilityIdentifier("consent-confirm")
        }
    }
}

struct ModeView: View {
    @EnvironmentObject var m: AppModel
    var body: some View {
        Screen_(title: "FloodRescue AI", subtitle: m.t("w.mode.who"), color: .frBlue, back: false,
                trailing: AnyView(Button { m.push(.lang) } label: { Image(systemName: "globe").font(.title3).foregroundStyle(.white) }.accessibilityIdentifier("open-lang"))) {
            Button { m.push(.sos) } label: { Text(m.t("w.mode.sos_quick")).action(.frRed) }.accessibilityIdentifier("mode-sos")
            Button { m.push(.home) } label: {
                VStack(alignment: .leading) { Text(m.t("w.mode.user")).font(.headline); Text(m.t("w.mode.user_sub")).font(.footnote).foregroundStyle(.secondary) }
            }.buttonStyle(.plain).card().accessibilityIdentifier("mode-user")
            VStack(alignment: .leading) { Text(m.t("w.mode.rescuer")).font(.headline); Text(m.t("ios.rescuer_na")).font(.footnote).foregroundStyle(.secondary) }
                .card().opacity(0.6)
            Text(m.t("w.mode.foot_emu").replacingOccurrences(of: "{ver}", with: Config.version))
                .font(.caption).foregroundStyle(.secondary).opacity(Config.useEmulator ? 1 : 0)
        }
    }
}

struct HomeView: View {
    @EnvironmentObject var m: AppModel
    @State private var haptics = Haptics.enabled
    var body: some View {
        Screen_(title: m.t("w.menu.title"), subtitle: m.t("w.menu.sub")) {
            row("w.menu.sos", nil, .sos, "menu-sos")
            row("w.menu.status", m.activeCase != nil ? "w.menu.active_case" : nil, .status, "menu-status")
            row("w.menu.family", "w.menu.family_sub", .family, "menu-family")
            Button { m.push(.lang) } label: { Label(m.t("w.settings.language"), systemImage: "globe") }.buttonStyle(.plain).card()
            Toggle(isOn: $haptics) { Label(m.t("ios.haptics"), systemImage: "iphone.radiowaves.left.and.right") }
                .onChange(of: haptics) { _, v in Haptics.enabled = v }.card().accessibilityIdentifier("settings-haptics")
        }
    }
    func row(_ t: String, _ sub: String?, _ s: Screen, _ id: String) -> some View {
        Button { m.push(s) } label: {
            VStack(alignment: .leading) { Text(m.t(t)).font(.headline); if let sub { Text(m.t(sub)).font(.footnote).foregroundStyle(.secondary) } }
        }.buttonStyle(.plain).card().accessibilityIdentifier(id)
    }
}

struct PriorityBadge: View {
    @EnvironmentObject var m: AppModel
    var t: TriageResult
    var body: some View {
        HStack { Circle().fill(Color(hex: t.color)).frame(width: 16, height: 16)
            Text(m.t("prio." + t.priority)).font(.headline) }
            .accessibilityIdentifier("triage-priority")
    }
}

struct SOSView: View {
    @EnvironmentObject var m: AppModel
    var chips: [(String, String)] {
        ["elders", "bedridden", "children", "disease"].map { ($0, m.t("chip." + $0)) } + Hazards.buttons.map { ($0, m.t("hazard." + $0)) } + [("none", m.t("chip.none"))]
    }
    var body: some View {
        Screen_(title: m.t("w.sos.title"), subtitle: m.t("w.sos.step")) {
            Text(m.t("w.sos.what")).font(.headline).frame(maxWidth: .infinity, alignment: .leading)
            TextField(m.t("w.sos.placeholder"), text: $m.text, axis: .vertical).lineLimit(3...6)
                .padding(12).background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 12)).accessibilityIdentifier("sos-text")
            FlowLayout(spacing: 8) {
                ForEach(chips, id: \.0) { c in
                    Button { Haptics.play(.selection); if m.shortcuts.contains(c.0) { m.shortcuts.remove(c.0) } else { m.shortcuts.insert(c.0) } } label: { Text(c.1).chip(on: m.shortcuts.contains(c.0)) }
                        .buttonStyle(.plain).accessibilityIdentifier("chip-\(c.0)")
                }
            }
            let tr = m.liveTriage, d = m.liveDraft
            VStack(alignment: .leading, spacing: 6) {
                Text(m.t("ios.live_triage")).font(.caption).foregroundStyle(.secondary)
                PriorityBadge(t: tr)
                if !d.hazards.isEmpty {
                    Text(d.hazards.map { Hazards.buttons.contains($0) ? m.t("hazard.\($0)") : m.t("situation.\($0)") }.joined(separator: " · ")).font(.footnote)
                }
            }.card()
            Text(m.t("w.sos.mic_hint")).font(.caption).foregroundStyle(.secondary)
            let hasInput = !m.text.trimmingCharacters(in: .whitespaces).isEmpty || !m.shortcuts.isEmpty
            Button { Haptics.play(.sosPress); Task { await m.review(withText: true) } } label: { Text(m.t("w.sos.review")).action(.frBlue, enabled: hasInput) }
                .disabled(!hasInput).accessibilityIdentifier("sos-review")
            Button { Haptics.play(.sosPress); Task { await m.review(withText: false) } } label: { Text(m.t("w.sos.send_now")).action(.frRed) }.accessibilityIdentifier("sos-now")
            Text("☎ " + m.t("common.call1669")).font(.callout.bold())
        }
        .sheet(isPresented: $m.showConfirm) { ConfirmSheet().environmentObject(m).presentationDetents([.large]) }
    }
}

struct ConfirmSheet: View {
    @EnvironmentObject var m: AppModel
    var body: some View {
        if let p = m.prepared {
            Screen_(title: m.t("w.confirm.send"), color: .frRed, back: false) {
                VStack(alignment: .leading, spacing: 8) {
                    PriorityBadge(t: p.triage)
                    if !p.draft.hazards.isEmpty {
                        Text(p.draft.hazards.map { Hazards.buttons.contains($0) ? m.t("hazard.\($0)") : m.t("situation.\($0)") }.joined(separator: " · ")).font(.subheadline)
                    }
                    Text(p.note.isEmpty ? m.t("w.confirm.no_text") : p.note).font(.callout)
                    ForEach(Array(p.triage.equipmentKeys.enumerated()), id: \.offset) { _, e in Text("• " + m.t(e.k, e.v)).font(.footnote) }
                    Label(p.lat != nil ? m.t("w.confirm.gps_ok") : m.t("w.confirm.gps_none"), systemImage: p.lat != nil ? "location.fill" : "location.slash").font(.footnote)
                }.card()
                if !m.sendError.isEmpty { Text(m.sendError).font(.footnote).foregroundStyle(.red) }
                Button { Task { await m.send() } } label: { Text(m.sending ? m.t("w.confirm.sending") : m.t("w.confirm.send")).action(.frRed, enabled: !m.sending) }
                    .disabled(m.sending).accessibilityIdentifier("confirm-send")
                Button { m.showConfirm = false } label: { Text(m.t("w.confirm.edit")).action(.frBlue) }.accessibilityIdentifier("confirm-edit")
                Button(role: .cancel) { m.showConfirm = false; m.pop() } label: { Text(m.t("common.cancel")).frame(maxWidth: .infinity).padding(8) }.accessibilityIdentifier("confirm-cancel")
            }
        }
    }
}

struct StatusView: View {
    @EnvironmentObject var m: AppModel
    var body: some View {
        Screen_(title: m.t("w.menu.status")) {
            if let ac = m.activeCase {
                VStack(alignment: .leading, spacing: 6) {
                    Text(m.t("w.status.case_id", ["id": ac.id])).font(.headline).accessibilityIdentifier("case-id")
                    if m.serverSaved { Label(m.t("w.status.saved"), systemImage: "checkmark.icloud") .font(.footnote) }
                    Text(m.t("w.status.sent_at", ["time": Date(timeIntervalSince1970: Double(ac.createdAt) / 1000).formatted(date: .omitted, time: .shortened)])).font(.footnote)
                    Text(m.t("w.status.sent_to", ["r": ac.rescuerCount, "f": ac.familyCount])).font(.footnote)
                    if ac.rescuerCount == 0 { Text(m.t("w.status.no_rescuers")).font(.footnote).foregroundStyle(.secondary) }
                }.card()
                VStack(alignment: .leading, spacing: 8) {
                    Text(m.t("w.status.progress")).font(.headline)
                    Label(m.t("status.SENT"), systemImage: "paperplane.fill").foregroundStyle(Color.frBlue)
                    ForEach(m.events) { e in
                        Label("\(m.t("status." + e.status)) · \(Date(timeIntervalSince1970: Double(e.at) / 1000).formatted(date: .omitted, time: .shortened))", systemImage: "circle.fill").font(.subheadline)
                    }
                }.card()
                let closed = m.events.contains { $0.status == "CANCELLED" || $0.status == "RESCUED" }
                if closed {
                    Button { m.finishCase() } label: { Text(m.t("w.status.finish")).action(.frBlue) }
                } else {
                    Button { Task { await m.cancelCase() } } label: { Text(m.t("w.status.cancel")).action(.frRed) }.accessibilityIdentifier("status-cancel")
                }
                Button { Task { await m.pollStatus() } } label: { Text(m.t("ios.refresh")).frame(maxWidth: .infinity).padding(8) }
            } else {
                Text(m.t("w.status.none")).card()
            }
        }
        .task(id: m.activeCase?.id) {
            while !Task.isCancelled && m.activeCase != nil { await m.pollStatus(); try? await Task.sleep(nanoseconds: 4_000_000_000) }
        }
    }
}

struct FamilyView: View {
    @EnvironmentObject var m: AppModel
    @State private var pasted = ""
    var body: some View {
        Screen_(title: m.t("w.menu.family"), subtitle: m.t("w.family.sub")) {
            VStack(spacing: 8) {
                Text(m.t("w.family.my_qr")).font(.headline)
                if let img = qr(m.pairLink) { Image(uiImage: img).interpolation(.none).resizable().scaledToFit().frame(width: 220, height: 220).accessibilityIdentifier("family-qr") }
                Text(m.pairLink).font(.caption2).textSelection(.enabled).multilineTextAlignment(.center)
                ShareLink(item: m.pairLink) { Label(m.t("w.family.copy_link"), systemImage: "square.and.arrow.up") }
                Text(m.t("w.family.qr_help1")).font(.caption).foregroundStyle(.secondary)
            }.frame(maxWidth: .infinity).card()
            VStack(alignment: .leading, spacing: 8) {
                Text(m.t("w.family.contacts", ["n": m.contacts.count])).font(.headline)
                if m.contacts.isEmpty { Text(m.t("w.family.none")).font(.footnote).foregroundStyle(.secondary) }
                ForEach(m.contacts, id: \.keyId) { c in
                    HStack { Text(c.label); Spacer(); Button(m.t("w.family.remove"), role: .destructive) { m.removeContact(c) } }
                }
                TextField(m.t("ios.paste_link"), text: $pasted).textFieldStyle(.roundedBorder).textInputAutocapitalization(.never).autocorrectionDisabled()
                Button(m.t("ios.add")) { m.addContact(link: pasted, label: ""); pasted = "" }.disabled(pasted.isEmpty)
            }.card()
        }
    }
    func qr(_ s: String) -> UIImage? {
        let f = CIFilter.qrCodeGenerator(); f.message = Data(s.utf8); f.correctionLevel = "M"
        guard let o = f.outputImage?.transformed(by: CGAffineTransform(scaleX: 8, y: 8)), let cg = CIContext().createCGImage(o, from: o.extent) else { return nil }
        return UIImage(cgImage: cg)
    }
}

/// Simple wrapping layout for chips
struct FlowLayout: Layout {
    var spacing: CGFloat = 8
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let w = proposal.width ?? 320
        var x: CGFloat = 0, y: CGFloat = 0, rowH: CGFloat = 0
        for s in subviews {
            let sz = s.sizeThatFits(.unspecified)
            if x + sz.width > w && x > 0 { x = 0; y += rowH + spacing; rowH = 0 }
            x += sz.width + spacing; rowH = max(rowH, sz.height)
        }
        return CGSize(width: w, height: y + rowH)
    }
    func placeSubviews(in b: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = b.minX, y = b.minY, rowH: CGFloat = 0
        for s in subviews {
            let sz = s.sizeThatFits(.unspecified)
            if x + sz.width > b.maxX && x > b.minX { x = b.minX; y += rowH + spacing; rowH = 0 }
            s.place(at: CGPoint(x: x, y: y), proposal: .unspecified)
            x += sz.width + spacing; rowH = max(rowH, sz.height)
        }
    }
}
