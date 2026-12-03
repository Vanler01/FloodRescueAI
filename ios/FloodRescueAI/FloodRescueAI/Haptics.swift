import CoreHaptics
import UIKit

/// BR-013 haptic feedback (plan.md §7.2) — values come from ~/Study/haptics/patterns.json.
/// System generators first; only the SOS press uses our own AHAP (sos_hold.ahap, copied from ~/Study/haptics/ahap).
/// Haptics are optional: never throw, never wait, can be turned off (fr.haptics).
enum Haptic: CaseIterable { case selection, sosPress, success, warning, error }

enum HapticPlan: Equatable {
    case selection
    case notification(UINotificationFeedbackGenerator.FeedbackType)
    case ahap(String, fallback: UIImpactFeedbackGenerator.FeedbackStyle)
}

@MainActor
enum Haptics {
    static var enabled: Bool {
        get { UserDefaults.standard.object(forKey: "fr.haptics") as? Bool ?? true }
        set { UserDefaults.standard.set(newValue, forKey: "fr.haptics") }
    }

    nonisolated static func plan(_ h: Haptic) -> HapticPlan {
        switch h {
        case .selection: .selection
        case .sosPress: .ahap("sos_hold", fallback: .heavy)
        case .success: .notification(.success)
        case .warning: .notification(.warning)
        case .error: .notification(.error)
        }
    }

    private static var engine: CHHapticEngine?

    static func play(_ h: Haptic) {
        guard enabled else { return }
        switch plan(h) {
        case .selection: UISelectionFeedbackGenerator().selectionChanged()
        case .notification(let t): UINotificationFeedbackGenerator().notificationOccurred(t)
        case .ahap(let name, let fallback):
            if !playAHAP(name) { UIImpactFeedbackGenerator(style: fallback).impactOccurred() }
        }
    }

    /// false = device has no Core Haptics or the file is missing → caller plays the fallback
    private static func playAHAP(_ name: String) -> Bool {
        guard CHHapticEngine.capabilitiesForHardware().supportsHaptics,
              let url = Bundle.main.url(forResource: name, withExtension: "ahap") else { return false }
        do {
            if engine == nil {
                let e = try CHHapticEngine()
                e.resetHandler = { [weak e] in try? e?.start() }
                engine = e
            }
            try engine?.start()
            try engine?.playPattern(from: url)
            return true
        } catch { return false }
    }
}
