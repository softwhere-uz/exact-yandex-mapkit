// exact-yandex-mapkit on iOS: the arithmetic of 0.4's pin look, the same code as android/PinLook.kt. It uses only
// Foundation, so test/swift.sh runs it with a Linux Swift toolchain against the table test/kotlin/PinLookTest.kt uses.
//
// A pin is a rounded lozenge with a bolt and a short text (a power, "120"), on a pointer whose tip is the station's
// point. Its fill and its glyph both say the status. Clusters of pins are a paper disc with the count, ringed by an
// arc whose length is the share of free stations in the cluster.
import Foundation

enum PinLook {
    /// The `look` a marker sets to be drawn as a pin.
    static let look = "pin"

    /// The most characters of `text` a pin draws.
    static let textMax = 5

    /// The selected pin's size, against an unselected one.
    static let selectedScale = 1.2

    /// The selection pop: the selected pin's icon scale starts here and springs to 1 in `popSeconds`.
    static let popFrom = 0.82
    static let popSeconds = 0.3

    // A damped spring (stiffness 439, damping 34, mass 1): ζ ≈ 0.81, so it settles in about 0.3 s with a slight
    // overshoot.
    private static let stiffness = 439.0
    private static let damping = 34.0
    private static let mass = 1.0

    /// The text a pin draws: trimmed, at most `textMax` characters.
    static func text(_ raw: String) -> String {
        String(raw.trimmingCharacters(in: .whitespacesAndNewlines).prefix(textMax))
    }

    /// A pin cluster's diameter, in points, by its count.
    static func clusterDiameter(_ count: Int) -> Int {
        switch count {
        case ..<10: return 32
        case ..<50: return 38
        case ..<200: return 44
        default: return 50
        }
    }

    /// The count a cluster shows.
    static func countLabel(_ count: Int) -> String { count > 999 ? "999+" : String(count) }

    /// The share of free stations in a cluster, in twelfths, so cluster images repeat and cache. Some free never
    /// rounds to none, and not all free never rounds to all.
    static func share12(free: Int, total: Int) -> Int {
        if total <= 0 || free <= 0 { return 0 }
        if free >= total { return 12 }
        return min(max(Int((12.0 * Double(free) / Double(total)).rounded()), 1), 11)
    }

    /// What a pin's image depends on; markers with the same key share one image.
    static func pinKey(status: String, text: String, accent: Bool, selected: Bool, night: Bool, label: String) -> String {
        "p|\(status)|\(text)|\(accent)|\(selected)|\(night)|\(label)"
    }

    /// What a pin cluster's image depends on.
    static func clusterKey(count: Int, share12: Int, night: Bool) -> String {
        "pc|\(clusterDiameter(count))|\(countLabel(count))|\(share12)|\(night)"
    }

    /// The selected pin's scale `t` seconds into the pop: `popFrom` at 0, 1 from `popSeconds` on.
    static func pop(_ t: Double) -> Double {
        if t <= 0 { return popFrom }
        if t >= popSeconds { return 1 }
        let w0 = (stiffness / mass).squareRoot()
        let zeta = damping / (2 * (stiffness * mass).squareRoot())
        let wd = w0 * (1 - zeta * zeta).squareRoot()
        let decay = exp(-zeta * w0 * t)
        return 1 - (1 - popFrom) * decay * (cos(wd * t) + zeta * w0 / wd * sin(wd * t))
    }
}
