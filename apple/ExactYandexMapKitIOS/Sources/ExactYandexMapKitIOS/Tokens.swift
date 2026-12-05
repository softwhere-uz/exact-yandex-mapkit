// exact-yandex-mapkit on iOS: the colours and names of 0.3's marker look, shared by markers, clusters and badges, and
// of 0.4's pin look. The same table as android/Tokens.kt.
//
// Hue means availability only: four status colours, each with its own glyph shape, so a colour-blind reader loses
// nothing. Power is the ring's style, drawn in a neutral ink. The colours are fixed (Yandex's tiles do not follow the
// app's theme); `night` swaps the paper and the ink, never a status colour.
import Foundation

enum Tokens {
    static let free: ARGB = 0xFF0A8754
    static let busy: ARGB = 0xFFB86E00
    static let offline: ARGB = 0xFFA8321A
    static let unknown: ARGB = 0xFF7C838D
    static let accent: ARGB = 0xFF2348C8

    static let ink: ARGB = 0xFF0B1512
    static let paper: ARGB = 0xFFFFFFFF
    static let nightInk: ARGB = 0xFFE8EBEF
    static let nightPaper: ARGB = 0xFF171A1F

    // 0.4's pin look (PinLook.swift). Unlike 0.3's, a pin's fill says its status, so the status colours have a day and
    // a night value, each with an ink that keeps its text at 4.5:1 or better (test/web.test.mjs checks the ratios).
    static let pinFree: ARGB = 0xFF0A7F50
    static let pinFreeNight: ARGB = 0xFF2FBF7F
    static let pinFreeInk: ARGB = 0xFFFFFFFF
    static let pinFreeInkNight: ARGB = 0xFF06130D
    static let pinBusy: ARGB = 0xFFF2A626
    static let pinBusyNight: ARGB = 0xFFFFB547
    static let pinBusyInk: ARGB = 0xFF1F1300
    static let pinOffline: ARGB = 0xFFC2412D
    static let pinOfflineNight: ARGB = 0xFFFF6B57
    static let pinUnknownBorder: ARGB = 0xFF8A909C
    static let pinUnknownBorderNight: ARGB = 0xFF6C727D
    static let pinUnknownInk: ARGB = 0xFF5B6270
    static let pinUnknownInkNight: ARGB = 0xFFA0A6B1
    /// The fill of an offline or unknown pin, and of a pin cluster.
    static let pinSurface: ARGB = 0xFFFFFFFF
    static let pinSurfaceNight: ARGB = 0xFF1E2229
    /// The outline round every pin and pin cluster, which parts it from the tiles.
    static let pinOutline: ARGB = 0xFFFFFFFF
    static let pinOutlineNight: ARGB = 0xFF0B0D12
    static let pinAccent: ARGB = 0xFF2A4FE0
    static let pinAccentNight: ARGB = 0xFF6F8BFF
    static let pinClusterInk: ARGB = 0xFF0B0D12
    static let pinClusterInkNight: ARGB = 0xFFF5F6F8
    /// A pin cluster's ring track, under the free arc.
    static let pinTrack: ARGB = 0x260F172A
    static let pinTrackNight: ARGB = 0x2EFFFFFF

    /// The ring styles, and the one a styled marker without a known `ring` gets.
    static let rings: Set<String> = ["thin", "thick", "halo", "split"]
    static let defaultRing = "thin"

    /// The glyph shapes.
    static let glyphs: Set<String> = ["fill", "ring", "bar", "dashed"]

    private static let classes: [String: String] = [
        "free": "free", "available": "free", "online": "free", "ok": "free",
        "busy": "busy", "occupied": "busy", "charging": "busy", "in_use": "busy", "tight": "busy",
        "offline": "offline", "unavailable": "offline", "broken": "offline", "maintenance": "offline",
        "out_of_order": "offline", "short": "offline",
    ]

    /// `free`, `busy`, `offline` or `unknown` for a status (or badge tone) name; `""` for no status. A `#rrggbb` value
    /// is `custom`.
    static func statusClass(_ status: String) -> String {
        let s = status.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if s.isEmpty { return "" }
        if s.hasPrefix("#") { return "custom" }
        return classes[s] ?? "unknown"
    }

    /// The colour a status (or badge tone) is drawn in. `accent` is the brand blue; a `#rrggbb` value is used as
    /// written; anything else unrecognised is grey.
    static func tone(_ status: String) -> ARGB {
        let s = status.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if s == "accent" { return accent }
        if s.hasPrefix("#") { return MarkerIcons.parseColor(s) ?? unknown }
        switch statusClass(s) {
        case "free": return free
        case "busy": return busy
        case "offline": return offline
        default: return unknown
        }
    }

    /// The ring style to draw: `ring` when it is one, else `defaultRing`.
    static func ring(_ ring: String) -> String { rings.contains(ring) ? ring : defaultRing }

    /// The glyph to draw: `glyph` when it is one, else the status's own (free: filled disc, busy: thick ring,
    /// offline: ring with a bar, unknown or none: dashed ring).
    static func glyph(_ glyph: String, status: String) -> String {
        if glyphs.contains(glyph) { return glyph }
        switch statusClass(status) {
        case "free", "custom": return "fill"
        case "busy": return "ring"
        case "offline": return "bar"
        default: return "dashed"
        }
    }

    /// A pin's status: `free`, `busy`, `offline` or `unknown` (also for no status), or a `#rrggbb` value as written.
    static func pinStatus(_ status: String) -> String {
        switch statusClass(status) {
        case "": return "unknown"
        case "custom": return status.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        case let c: return c
        }
    }

    static func inkColor(night: Bool) -> ARGB { night ? nightInk : ink }
    static func paperColor(night: Bool) -> ARGB { night ? nightPaper : paper }
}
