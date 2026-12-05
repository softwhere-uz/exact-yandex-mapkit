// exact-yandex-mapkit on Android: the arithmetic of 0.4's pin look, free of Android so test/kotlin.sh runs it on a
// plain JVM. apple/…/PinLook.swift is the same code, and test/swift.sh checks it against the same table.
//
// A pin is a rounded lozenge with a bolt and a short text (a power, "120"), on a pointer whose tip is the station's
// point. Its fill and its glyph both say the status. Clusters of pins are a paper disc with the count, ringed by an
// arc whose length is the share of free stations in the cluster.
package uz.softwhere.exactyandexmapkit

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object PinLook {
    /** The `look` a marker sets to be drawn as a pin. */
    const val LOOK = "pin"

    /** The most characters of `text` a pin draws. */
    const val TEXT_MAX = 5

    /** The selected pin's size, against an unselected one. */
    const val SELECTED_SCALE = 1.2f

    /** The selection pop: the selected pin's icon scale starts here and springs to 1 in [POP_SECONDS]. */
    const val POP_FROM = 0.82
    const val POP_SECONDS = 0.3

    // A damped spring (stiffness 439, damping 34, mass 1): ζ ≈ 0.81, so it settles in about 0.3 s with a slight
    // overshoot.
    private const val STIFFNESS = 439.0
    private const val DAMPING = 34.0
    private const val MASS = 1.0

    /** The text a pin draws: trimmed, at most [TEXT_MAX] characters. */
    fun text(raw: String): String = raw.trim().take(TEXT_MAX)

    /** The most characters (graphemes) of a selected marker's `label` its caption draws, the ellipsis included. */
    const val CAPTION_MAX = 28

    /**
     * A selected marker's caption: the label with its runs of space made one, whole when it fits in [max] graphemes,
     * else cut to `max − 1` of them and ended with "…". The cut goes back to the last space when that keeps at least
     * half the caption, so a word is not split, and drops the punctuation it would leave at the end. A cut never
     * splits a grapheme (an accent from its letter, an emoji's parts).
     */
    fun caption(raw: String, max: Int = CAPTION_MAX): String {
        val s = raw.trim().replace(Regex("\\s+"), " ")
        val graphemes = java.text.BreakIterator.getCharacterInstance()
        graphemes.setText(s)
        val ends = ArrayList<Int>()
        var end = graphemes.next()
        while (end != java.text.BreakIterator.DONE) { ends.add(end); end = graphemes.next() }
        if (ends.size <= max || max < 2) return s
        var cut = ends[max - 2]
        val space = s.lastIndexOf(' ', cut)
        if (space >= ends[max / 2 - 1]) cut = space
        return s.substring(0, cut).trimEnd(' ', ',', '·', '-', '–', '—', '.', ';', ':') + "…"
    }

    /** A pin cluster's diameter, in dp, by its count. */
    fun clusterDiameter(count: Int): Int = when {
        count < 10 -> 32
        count < 50 -> 38
        count < 200 -> 44
        else -> 50
    }

    /** The count a cluster shows. */
    fun countLabel(count: Int): String = if (count > 999) "999+" else count.toString()

    /** The share of free stations in a cluster, in twelfths, so cluster images repeat and cache. Some free never
     * rounds to none, and not all free never rounds to all. */
    fun share12(free: Int, total: Int): Int {
        if (total <= 0 || free <= 0) return 0
        if (free >= total) return 12
        return (12.0 * free / total).roundToInt().coerceIn(1, 11)
    }

    /** What a pin's image depends on; markers with the same key share one image. */
    fun pinKey(status: String, text: String, accent: Boolean, selected: Boolean, night: Boolean, label: String): String =
        "p|$status|$text|$accent|$selected|$night|$label"

    /** What a pin cluster's image depends on. */
    fun clusterKey(count: Int, share12: Int, night: Boolean): String =
        "pc|${clusterDiameter(count)}|${countLabel(count)}|$share12|$night"

    /** The selected pin's scale `t` seconds into the pop: [POP_FROM] at 0, 1 from [POP_SECONDS] on. */
    fun pop(t: Double): Double {
        if (t <= 0.0) return POP_FROM
        if (t >= POP_SECONDS) return 1.0
        val w0 = sqrt(STIFFNESS / MASS)
        val zeta = DAMPING / (2 * sqrt(STIFFNESS * MASS))
        val wd = w0 * sqrt(1 - zeta * zeta)
        val decay = exp(-zeta * w0 * t)
        return 1.0 - (1.0 - POP_FROM) * decay * (cos(wd * t) + zeta * w0 / wd * sin(wd * t))
    }
}
