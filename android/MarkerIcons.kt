// exact-yandex-mapkit on Android: marker and cluster icons drawn in code, so a package needs no image assets.
//
// A marker is a white disc inside a ring in its category's colour (`kind`), with a dot in its status's colour
// (`status`) at the lower right; the selected marker is larger and carries its `label` underneath. A cluster is a
// disc in the ring colour of its most common kind with its count. Bitmaps are cached by what they show, so a
// thousand markers of four kinds and three statuses make twelve bitmaps.
package uz.softwhere.exactyandexmapkit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache

class MarkerIcons(private val density: Float) {
    companion object {
        private const val MARKER_DP = 30f
        private const val SELECTED_DP = 40f
        private const val CLUSTER_DP = 38f
        private const val RING_FRACTION = 0.16f
        private const val DOT_FRACTION = 0.34f
        private const val LABEL_SP = 12f
        private const val LABEL_MAX = 28

        /** Ring colours for common kinds; any `#rrggbb` kind is used as written, any other string gets a stable
         * colour from [PALETTE]. */
        private val KINDS = mapOf(
            "dc" to 0xFFF97316.toInt(), "fast" to 0xFFF97316.toInt(), "ccs" to 0xFFF97316.toInt(), "chademo" to 0xFFEA580C.toInt(),
            "gbt" to 0xFFDC2626.toInt(), "ac" to 0xFF2563EB.toInt(), "type2" to 0xFF2563EB.toInt(), "slow" to 0xFF16A34A.toInt(),
            "fuel" to 0xFF7C3AED.toInt(), "service" to 0xFF0891B2.toInt(),
        )
        private val PALETTE = intArrayOf(0xFF2563EB.toInt(), 0xFFF97316.toInt(), 0xFF16A34A.toInt(), 0xFF7C3AED.toInt(), 0xFF0891B2.toInt(), 0xFFDB2777.toInt())
        private const val DEFAULT_KIND = 0xFF6B7280.toInt()

        private val STATUSES = mapOf(
            "available" to 0xFF22C55E.toInt(), "free" to 0xFF22C55E.toInt(), "online" to 0xFF22C55E.toInt(),
            "busy" to 0xFFF59E0B.toInt(), "occupied" to 0xFFF59E0B.toInt(), "charging" to 0xFFF59E0B.toInt(),
            "offline" to 0xFFEF4444.toInt(), "unavailable" to 0xFFEF4444.toInt(), "broken" to 0xFFEF4444.toInt(),
        )
        private const val UNKNOWN_STATUS = 0xFF9CA3AF.toInt()

        fun kindColor(kind: String): Int {
            val k = kind.trim().lowercase()
            if (k.isEmpty()) return DEFAULT_KIND
            KINDS[k]?.let { return it }
            if (k.startsWith("#")) runCatching { return Color.parseColor(k) }
            return PALETTE[Math.floorMod(k.hashCode(), PALETTE.size)]
        }

        fun statusColor(status: String): Int? {
            val s = status.trim().lowercase()
            if (s.isEmpty()) return null
            return STATUSES[s] ?: if (s.startsWith("#")) runCatching { Color.parseColor(s) }.getOrNull() else UNKNOWN_STATUS
        }
    }

    private val cache = LruCache<String, Bitmap>(64)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }

    /** The marker's bitmap; its anchor is the disc's centre, which [anchorY] gives as a fraction of the height. */
    fun marker(spec: MarkerSpec, selected: Boolean, night: Boolean): Bitmap {
        val label = if (selected) spec.label.take(LABEL_MAX) else ""
        val key = "m|${kindColor(spec.kind)}|${statusColor(spec.status)}|$selected|$night|$label"
        return cache.get(key) ?: drawMarker(kindColor(spec.kind), statusColor(spec.status), selected, night, label).also { cache.put(key, it) }
    }

    /** Where the disc's centre sits in [marker]'s bitmap, as a fraction of its height. */
    fun anchorY(selected: Boolean, hasLabel: Boolean): Float {
        if (!selected || !hasLabel) return 0.5f
        val disc = SELECTED_DP * density
        return (disc / 2f) / (disc + labelHeight())
    }

    fun cluster(count: Int, color: Int): Bitmap {
        val key = "c|$count|$color"
        return cache.get(key) ?: drawCluster(count, color).also { cache.put(key, it) }
    }

    private fun labelHeight(): Float = LABEL_SP * density * 1.6f

    private fun drawMarker(ring: Int, status: Int?, selected: Boolean, night: Boolean, label: String): Bitmap {
        val disc = (if (selected) SELECTED_DP else MARKER_DP) * density
        text.textSize = LABEL_SP * density
        val labelWidth = if (label.isEmpty()) 0f else text.measureText(label) + 12 * density
        val width = maxOf(disc, labelWidth).toInt().coerceAtLeast(1)
        val height = (disc + if (label.isEmpty()) 0f else labelHeight()).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = width / 2f
        val cy = disc / 2f
        val r = disc / 2f - density
        fill.color = ring
        canvas.drawCircle(cx, cy, r, fill)
        fill.color = if (night) 0xFF1F2937.toInt() else Color.WHITE
        canvas.drawCircle(cx, cy, r * (1f - RING_FRACTION * 2f), fill)
        if (status != null) {
            val dotR = r * DOT_FRACTION
            val dx = cx + r * 0.62f
            val dy = cy + r * 0.62f
            fill.color = if (night) 0xFF111827.toInt() else Color.WHITE
            canvas.drawCircle(dx.coerceAtMost(width - dotR - 1), dy.coerceAtMost(disc - dotR - 1), dotR + density * 1.5f, fill)
            fill.color = status
            canvas.drawCircle(dx.coerceAtMost(width - dotR - 1), dy.coerceAtMost(disc - dotR - 1), dotR, fill)
        }
        if (label.isNotEmpty()) {
            val baseline = disc + LABEL_SP * density * 1.2f
            text.style = Paint.Style.STROKE
            text.strokeWidth = 3 * density
            text.color = if (night) 0xFF111827.toInt() else Color.WHITE
            canvas.drawText(label, cx, baseline, text)
            text.style = Paint.Style.FILL
            text.color = if (night) Color.WHITE else 0xFF111827.toInt()
            canvas.drawText(label, cx, baseline, text)
        }
        return bitmap
    }

    private fun drawCluster(count: Int, color: Int): Bitmap {
        val label = if (count > 999) "999+" else count.toString()
        val side = (CLUSTER_DP * density * if (label.length > 2) 1.2f else 1f).toInt()
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = side / 2f
        fill.color = Color.WHITE
        canvas.drawCircle(c, c, c - density, fill)
        fill.color = color
        canvas.drawCircle(c, c, c - 3.5f * density, fill)
        text.style = Paint.Style.FILL
        text.color = Color.WHITE
        text.textSize = 13 * density
        canvas.drawText(label, c, c - (text.descent() + text.ascent()) / 2f, text)
        return bitmap
    }
}
