// exact-yandex-mapkit on Android: the colours and names of 0.3's marker look, shared by markers, clusters and badges,
// and of 0.4's pin look.
//
// Hue means availability only: four status colours, each with its own glyph shape, so a colour-blind reader loses
// nothing. Power is the ring's style, drawn in a neutral ink. The colours are fixed (Yandex's tiles do not follow the
// app's theme); `night` swaps the paper and the ink, never a status colour. apple/…/Tokens.swift holds the same table.
package uz.softwhere.exactyandexmapkit

import android.graphics.Color

object Tokens {
    const val FREE = 0xFF0A8754.toInt()
    const val BUSY = 0xFFB86E00.toInt()
    const val OFFLINE = 0xFFA8321A.toInt()
    const val UNKNOWN = 0xFF7C838D.toInt()
    const val ACCENT = 0xFF2348C8.toInt()

    const val INK = 0xFF0B1512.toInt()
    const val PAPER = 0xFFFFFFFF.toInt()
    const val NIGHT_INK = 0xFFE8EBEF.toInt()
    const val NIGHT_PAPER = 0xFF171A1F.toInt()

    // 0.4's pin look (PinLook.kt). Unlike 0.3's, a pin's fill says its status, so the status colours have a day and a
    // night value, each with an ink that keeps its text at 4.5:1 or better (test/web.test.mjs checks the ratios).
    const val PIN_FREE = 0xFF0A7F50.toInt()
    const val PIN_FREE_NIGHT = 0xFF2FBF7F.toInt()
    const val PIN_FREE_INK = 0xFFFFFFFF.toInt()
    const val PIN_FREE_INK_NIGHT = 0xFF06130D.toInt()
    const val PIN_BUSY = 0xFFF2A626.toInt()
    const val PIN_BUSY_NIGHT = 0xFFFFB547.toInt()
    const val PIN_BUSY_INK = 0xFF1F1300.toInt()
    const val PIN_OFFLINE = 0xFFC2412D.toInt()
    const val PIN_OFFLINE_NIGHT = 0xFFFF6B57.toInt()
    const val PIN_UNKNOWN_BORDER = 0xFF8A909C.toInt()
    const val PIN_UNKNOWN_BORDER_NIGHT = 0xFF6C727D.toInt()
    const val PIN_UNKNOWN_INK = 0xFF5B6270.toInt()
    const val PIN_UNKNOWN_INK_NIGHT = 0xFFA0A6B1.toInt()
    /** The fill of an offline or unknown pin, and of a pin cluster. */
    const val PIN_SURFACE = 0xFFFFFFFF.toInt()
    const val PIN_SURFACE_NIGHT = 0xFF1E2229.toInt()
    /** The outline round every pin and pin cluster, which parts it from the tiles. */
    const val PIN_OUTLINE = 0xFFFFFFFF.toInt()
    const val PIN_OUTLINE_NIGHT = 0xFF0B0D12.toInt()
    const val PIN_ACCENT = 0xFF2A4FE0.toInt()
    const val PIN_ACCENT_NIGHT = 0xFF6F8BFF.toInt()
    const val PIN_CLUSTER_INK = 0xFF0B0D12.toInt()
    const val PIN_CLUSTER_INK_NIGHT = 0xFFF5F6F8.toInt()
    /** A pin cluster's ring track, under the free arc. */
    const val PIN_TRACK = 0x260F172A.toInt()
    const val PIN_TRACK_NIGHT = 0x2EFFFFFF.toInt()

    /** The ring styles, and the one a styled marker without a known `ring` gets. */
    val RINGS = setOf("thin", "thick", "halo", "split")
    const val DEFAULT_RING = "thin"

    /** The glyph shapes. */
    val GLYPHS = setOf("fill", "ring", "bar", "dashed")

    private val CLASSES = mapOf(
        "free" to "free", "available" to "free", "online" to "free", "ok" to "free",
        "busy" to "busy", "occupied" to "busy", "charging" to "busy", "in_use" to "busy", "tight" to "busy",
        "offline" to "offline", "unavailable" to "offline", "broken" to "offline", "maintenance" to "offline",
        "out_of_order" to "offline", "short" to "offline",
    )

    /** `free`, `busy`, `offline` or `unknown` for a status (or badge tone) name; `""` for no status. A `#rrggbb`
     * value is `custom`. */
    fun statusClass(status: String): String {
        val s = status.trim().lowercase()
        if (s.isEmpty()) return ""
        if (s.startsWith("#")) return "custom"
        return CLASSES[s] ?: "unknown"
    }

    /** The colour a status (or badge tone) is drawn in. `accent` is the brand blue; a `#rrggbb` value is used as
     * written; anything else unrecognised is grey. */
    fun tone(status: String): Int {
        val s = status.trim().lowercase()
        if (s == "accent") return ACCENT
        if (s.startsWith("#")) return runCatching { Color.parseColor(s) }.getOrDefault(UNKNOWN)
        return when (statusClass(s)) {
            "free" -> FREE
            "busy" -> BUSY
            "offline" -> OFFLINE
            else -> UNKNOWN
        }
    }

    /** The ring style to draw: `ring` when it is one, else [DEFAULT_RING]. */
    fun ring(ring: String): String = ring.takeIf { it in RINGS } ?: DEFAULT_RING

    /** The glyph to draw: `glyph` when it is one, else the status's own (free: filled disc, busy: thick ring,
     * offline: ring with a bar, unknown or none: dashed ring). */
    fun glyph(glyph: String, status: String): String {
        if (glyph in GLYPHS) return glyph
        return when (statusClass(status)) {
            "free", "custom" -> "fill"
            "busy" -> "ring"
            "offline" -> "bar"
            else -> "dashed"
        }
    }

    /** A pin's status: `free`, `busy`, `offline` or `unknown` (also for no status), or a `#rrggbb` value as written. */
    fun pinStatus(status: String): String = when (val c = statusClass(status)) {
        "" -> "unknown"
        "custom" -> status.trim().lowercase()
        else -> c
    }

    fun ink(night: Boolean): Int = if (night) NIGHT_INK else INK
    fun paper(night: Boolean): Int = if (night) NIGHT_PAPER else PAPER
}
