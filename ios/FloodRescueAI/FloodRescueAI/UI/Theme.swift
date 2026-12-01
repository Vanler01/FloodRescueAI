import SwiftUI

extension Color {
    init(hex: UInt32) { self.init(red: Double((hex >> 16) & 255) / 255, green: Double((hex >> 8) & 255) / 255, blue: Double(hex & 255) / 255) }
    static let frRed = Color(hex: 0xD32F2F)     // user (Android red)
    static let frBlue = Color(hex: 0x1565C0)    // rescuer / neutral screens (Android blue)
}

/// Card: Liquid Glass on iOS 26+, Material-like surface before.
struct CardStyle: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 26, *) {
            content.padding(14).frame(maxWidth: .infinity, alignment: .leading).glassEffect(.regular, in: .rect(cornerRadius: 20))
        } else {
            content.padding(14).frame(maxWidth: .infinity, alignment: .leading)
                .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 16))
                .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.primary.opacity(0.08)))
        }
    }
}

/// Filled action button (tinted glass on iOS 26+).
struct ActionStyle: ViewModifier {
    var color: Color; var enabled = true
    func body(content: Content) -> some View {
        if #available(iOS 26, *) {
            content.font(.headline).foregroundStyle(.white).padding(.vertical, 14).frame(maxWidth: .infinity)
                .glassEffect(.regular.tint(enabled ? color : .gray).interactive(), in: .capsule)
        } else {
            content.font(.headline).foregroundStyle(.white).padding(.vertical, 14).frame(maxWidth: .infinity)
                .background(enabled ? color : Color.gray.opacity(0.5), in: Capsule())
        }
    }
}

/// Chip (toggle)
struct ChipStyle: ViewModifier {
    var on: Bool; var color: Color
    func body(content: Content) -> some View {
        let base = content.font(.subheadline).padding(.horizontal, 12).padding(.vertical, 8)
        if #available(iOS 26, *) {
            base.foregroundStyle(on ? .white : .primary).glassEffect(on ? .regular.tint(color).interactive() : .regular.interactive(), in: .capsule)
        } else {
            base.foregroundStyle(on ? .white : .primary).background(on ? color : Color.secondary.opacity(0.15), in: Capsule())
        }
    }
}

extension View {
    func card() -> some View { modifier(CardStyle()) }
    func action(_ c: Color, enabled: Bool = true) -> some View { modifier(ActionStyle(color: c, enabled: enabled)) }
    func chip(on: Bool, _ c: Color = .frRed) -> some View { modifier(ChipStyle(on: on, color: c)) }
}

struct Screen_<Content: View>: View {
    @EnvironmentObject var m: AppModel
    var title: String; var subtitle = ""; var color: Color = .frRed; var back = true
    var trailing: AnyView? = nil
    @ViewBuilder var content: () -> Content
    var body: some View {
        VStack(spacing: 0) {
            HStack(alignment: .center) {
                if back && m.path.count > 1 {
                    Button { m.pop() } label: { Image(systemName: "chevron.left").font(.title3.bold()) }.accessibilityLabel(m.t("common.back"))
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.title2.bold())
                    if !subtitle.isEmpty { Text(subtitle).font(.footnote).opacity(0.9) }
                }
                Spacer()
                trailing
            }
            .foregroundStyle(.white).padding(.horizontal, 16).padding(.vertical, 14).background(color)
            ScrollView { VStack(spacing: 12) { content() }.padding(16) }
        }
        .background(Color(.systemGroupedBackground))
        .overlay(alignment: .bottom) {
            if !m.toast.isEmpty {
                Text(m.toast).font(.footnote).padding(10).background(.thinMaterial, in: Capsule()).padding(.bottom, 20)
                    .task(id: m.toast) { try? await Task.sleep(nanoseconds: 3_000_000_000); m.toast = "" }
            }
        }
    }
}
