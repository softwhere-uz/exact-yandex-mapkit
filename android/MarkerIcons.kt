// exact-yandex-mapkit on Android: marker and cluster icons drawn in code, so a package needs no image assets.
//
// Two marker looks (Props.kt says which a marker gets):
// - 0.2's: a white disc inside a ring in its category's colour (`kind`), with a dot in its status's colour (`status`)
//   at the lower right. A cluster is a disc in the ring colour of its most common kind with its count.
// - 0.3's (Tokens.kt): a paper disc inside a neutral ink ring whose style says the power (`thin`, `thick`, `halo`,
//   `split`), with a centre glyph in the status's colour whose shape repeats the status (`fill`, `ring`, `bar`,
//   `dashed`). With an icon, the icon fills the ring and the glyph moves to the lower right. A cluster is a paper disc
//   with an ink ring and its count, plus a green dot when any of its markers is free.
// Either way the selected marker is larger and carries its `label` underneath. A badge is a paper pill with a dot
// and a border in its tone's colour, and a pointer, drawn above its point so it clears a marker there.
//
// Bitmaps are cached by what they show, so a thousand markers of four ring styles and four statuses make sixteen.
// MapKit is handed one ImageProvider per look (`*Image`), never a new provider per placemark, as the iOS half shares
// its UIImages. With an anonymous provider per placemark, a clustered collection of ~1,900 placemarks drew none of its
// clusters or markers on an Android 15 emulator (MapKit 4.45 lite), not after minutes nor after moving the map; 60 drew.
package uz.softwhere.exactyandexmapkit

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import com.yandex.runtime.image.ImageProvider
import kotlin.math.PI
import kotlin.math.max

class MarkerIcons(private val density: Float) {
    companion object {
        private const val MARKER_DP = 30f
        private const val SELECTED_DP = 40f
        private const val CLUSTER_DP = 38f
        private const val RING_FRACTION = 0.16f
        private const val DOT_FRACTION = 0.34f
        private const val LABEL_SP = 12f
        private const val LABEL_MAX = 28

        // 0.3's look, as fractions of the disc's diameter (thin ring 1.8 dp and thick 3.9 dp on a 30 dp marker).
        private const val THIN = 0.06f
        private const val THICK = 0.13f
        private const val HALO = 0.05f
        private const val HALO_GAP = 0.05f
        private const val HALO_ALPHA = 0.55f
        private const val GLYPH = 0.42f
        private const val DASHES = 8

        // Badges, in dp and sp.
        private const val BADGE_SP = 12f
        private const val BADGE_H_DP = 22f
        private const val BADGE_PAD_DP = 8f
        private const val BADGE_DOT_DP = 6f
        private const val BADGE_BORDER_DP = 1.5f
        private const val BADGE_POINTER_DP = 5f

        /** The empty space under a badge's pointer, so a badge on a marker's point sits just above the marker. */
        private const val BADGE_GAP_DP = MARKER_DP / 2f + 1f

        /** The side an icon is decoded to: the selected marker's disc. */
        const val ICON_DP = SELECTED_DP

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

    private val cache = LruCache<String, Bitmap>(96)
    private val providers = LruCache<String, ImageProvider>(96)
    private var serial = 0
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }

    /** The marker's bitmap; its anchor is the disc's centre, which [anchorY] gives as a fraction of the height.
     * `icon` is the marker's decoded icon, or null while it loads (or when it has none). */
    fun marker(spec: MarkerSpec, selected: Boolean, night: Boolean, icon: Bitmap? = null): Bitmap {
        val key = markerKey(spec, selected, night, icon)
        return cache.get(key) ?: drawLook(spec, selected, night, icon).also { cache.put(key, it) }
    }

    /** [marker] as MapKit's image, shared by every marker that looks the same. */
    fun markerImage(spec: MarkerSpec, selected: Boolean, night: Boolean, icon: Bitmap? = null): ImageProvider =
        provider(markerKey(spec, selected, night, icon)) { marker(spec, selected, night, icon) }

    private fun markerKey(spec: MarkerSpec, selected: Boolean, night: Boolean, icon: Bitmap?): String {
        val label = if (selected) spec.label.take(LABEL_MAX) else ""
        if (spec.styled) {
            val ring = Tokens.ring(spec.ring)
            val glyph = Tokens.glyph(spec.glyph, spec.status)
            val tone = Tokens.tone(spec.status)
            return "s|$ring|$glyph|$tone|$selected|$night|$label|${if (icon != null) spec.icon else ""}"
        }
        return "m|${kindColor(spec.kind)}|${statusColor(spec.status)}|$selected|$night|$label"
    }

    private fun drawLook(spec: MarkerSpec, selected: Boolean, night: Boolean, icon: Bitmap?): Bitmap {
        val label = if (selected) spec.label.take(LABEL_MAX) else ""
        if (spec.styled) return drawStyled(Tokens.ring(spec.ring), Tokens.glyph(spec.glyph, spec.status), Tokens.tone(spec.status),
            selected, night, label, icon)
        return drawMarker(kindColor(spec.kind), statusColor(spec.status), selected, night, label)
    }

    /** One provider per look, so MapKit keeps a single image for it; its id is a serial, unique per drawn bitmap. */
    private fun provider(key: String, bitmap: () -> Bitmap): ImageProvider =
        providers.get(key) ?: ImageProvider.fromBitmap(bitmap(), true, "exact-yandex-mapkit-${++serial}").also { providers.put(key, it) }

    /** A 0.3 cluster: paper, an ink ring and the count, with a green dot when any marker in it is free. */
    fun styledCluster(count: Int, anyFree: Boolean, night: Boolean): Bitmap {
        val key = "sc|$count|$anyFree|$night"
        return cache.get(key) ?: drawStyledCluster(count, anyFree, night).also { cache.put(key, it) }
    }

    /** [styledCluster] as MapKit's image. */
    fun styledClusterImage(count: Int, anyFree: Boolean, night: Boolean): ImageProvider =
        provider("sc|$count|$anyFree|$night") { styledCluster(count, anyFree, night) }

    /** A badge's bitmap; its anchor is the bottom centre (0.5, 1), its point. */
    fun badge(text: String, tone: String, night: Boolean): Bitmap {
        val color = Tokens.tone(tone)
        val key = "b|$text|$color|$night"
        return cache.get(key) ?: drawBadge(text, color, night).also { cache.put(key, it) }
    }

    /** [badge] as MapKit's image. */
    fun badgeImage(text: String, tone: String, night: Boolean): ImageProvider =
        provider("b|$text|${Tokens.tone(tone)}|$night") { badge(text, tone, night) }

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

    /** [cluster] as MapKit's image. */
    fun clusterImage(count: Int, color: Int): ImageProvider = provider("c|$count|$color") { cluster(count, color) }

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
        if (label.isNotEmpty()) drawLabel(canvas, label, cx, disc, night)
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

    private fun drawStyled(ring: String, glyph: String, tone: Int, selected: Boolean, night: Boolean, label: String, icon: Bitmap?): Bitmap {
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
        val ink = Tokens.ink(night)
        val paper = Tokens.paper(night)
        fill.color = paper
        canvas.drawCircle(cx, cy, r, fill)
        val inner = drawRing(canvas, ring, cx, cy, r, disc, ink)
        if (icon != null) {
            drawIcon(canvas, icon, cx, cy, inner - density * 0.5f)
            val g = r * 0.34f
            val gx = cx + r * 0.62f
            val gy = cy + r * 0.62f
            fill.color = paper
            canvas.drawCircle(gx, gy, g + density * 1.5f, fill)
            drawGlyph(canvas, glyph, gx, gy, g, tone)
        } else {
            drawGlyph(canvas, glyph, cx, cy, r * GLYPH, tone)
        }
        if (label.isNotEmpty()) drawLabel(canvas, label, cx, disc, night)
        return bitmap
    }

    /** Draws the ink ring of style `ring` inside radius `r`; returns the radius left inside it. */
    private fun drawRing(canvas: Canvas, ring: String, cx: Float, cy: Float, r: Float, disc: Float, ink: Int): Float {
        stroke.pathEffect = null
        stroke.strokeCap = Paint.Cap.BUTT
        stroke.color = ink
        val thin = disc * THIN
        val thick = disc * THICK
        when (ring) {
            "thick" -> { circleStroke(canvas, cx, cy, r, thick); return r - thick }
            "halo" -> {
                val halo = disc * HALO
                stroke.color = withAlpha(ink, HALO_ALPHA)
                circleStroke(canvas, cx, cy, r, halo)
                stroke.color = ink
                val outer = r - halo - disc * HALO_GAP
                circleStroke(canvas, cx, cy, outer, thick)
                return outer - thick
            }
            "split" -> {
                // Left half thin, right half thick: AC and DC on one site.
                stroke.strokeWidth = thin
                val t = RectF(cx - r + thin / 2, cy - r + thin / 2, cx + r - thin / 2, cy + r - thin / 2)
                canvas.drawArc(t, 90f, 180f, false, stroke)
                stroke.strokeWidth = thick
                val k = RectF(cx - r + thick / 2, cy - r + thick / 2, cx + r - thick / 2, cy + r - thick / 2)
                canvas.drawArc(k, -90f, 180f, false, stroke)
                return r - thick
            }
            else -> { circleStroke(canvas, cx, cy, r, thin); return r - thin }
        }
    }

    /** A ring of width `w` whose outer edge is radius `outer`. */
    private fun circleStroke(canvas: Canvas, cx: Float, cy: Float, outer: Float, w: Float) {
        stroke.strokeWidth = w
        canvas.drawCircle(cx, cy, outer - w / 2f, stroke)
    }

    /** The status glyph of radius `g` in `tone`: a filled disc, a thick ring, a ring with a bar, or a dashed ring. */
    private fun drawGlyph(canvas: Canvas, glyph: String, cx: Float, cy: Float, g: Float, tone: Int) {
        stroke.color = tone
        stroke.pathEffect = null
        stroke.strokeCap = Paint.Cap.BUTT
        when (glyph) {
            "ring" -> circleStroke(canvas, cx, cy, g, g * 0.55f)
            "bar" -> {
                val w = g * 0.32f
                circleStroke(canvas, cx, cy, g, w)
                val d = (g - w / 2f) * 0.7071f
                stroke.strokeWidth = w
                canvas.drawLine(cx - d, cy + d, cx + d, cy - d, stroke)
            }
            "dashed" -> {
                val w = g * 0.32f
                val radius = g - w / 2f
                val dash = (2 * PI * radius).toFloat() / (DASHES * 2)
                stroke.pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
                stroke.strokeWidth = w
                canvas.drawCircle(cx, cy, radius, stroke)
                stroke.pathEffect = null
            }
            else -> { fill.color = tone; canvas.drawCircle(cx, cy, g, fill) }
        }
    }

    /** `icon` scaled to cover a circle of radius `radius`, clipped to it. */
    private fun drawIcon(canvas: Canvas, icon: Bitmap, cx: Float, cy: Float, radius: Float) {
        if (radius <= 0f || icon.width <= 0 || icon.height <= 0) return
        val scale = (radius * 2f) / minOf(icon.width, icon.height)
        val shader = BitmapShader(icon, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(cx - icon.width * scale / 2f, cy - icon.height * scale / 2f)
        })
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        canvas.drawCircle(cx, cy, radius, paint)
    }

    private fun drawLabel(canvas: Canvas, label: String, cx: Float, disc: Float, night: Boolean) {
        val baseline = disc + LABEL_SP * density * 1.2f
        text.textSize = LABEL_SP * density
        text.style = Paint.Style.STROKE
        text.strokeWidth = 3 * density
        text.color = if (night) 0xFF111827.toInt() else Color.WHITE
        canvas.drawText(label, cx, baseline, text)
        text.style = Paint.Style.FILL
        text.color = if (night) Color.WHITE else 0xFF111827.toInt()
        canvas.drawText(label, cx, baseline, text)
    }

    private fun drawStyledCluster(count: Int, anyFree: Boolean, night: Boolean): Bitmap {
        val label = if (count > 999) "999+" else count.toString()
        val side = (CLUSTER_DP * density * if (label.length > 2) 1.2f else 1f).toInt()
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = side / 2f
        val r = c - density
        fill.color = Tokens.paper(night)
        canvas.drawCircle(c, c, r, fill)
        stroke.pathEffect = null
        stroke.color = Tokens.ink(night)
        circleStroke(canvas, c, c, r, 2.5f * density)
        text.style = Paint.Style.FILL
        text.color = Tokens.ink(night)
        text.textSize = 13 * density
        canvas.drawText(label, c, c - (text.descent() + text.ascent()) / 2f, text)
        if (anyFree) {
            val dot = 4.5f * density
            val dx = c + r * 0.68f
            val dy = c - r * 0.68f
            fill.color = Tokens.paper(night)
            canvas.drawCircle(dx.coerceAtMost(side - dot - 1), dy.coerceAtLeast(dot + 1), dot + 1.5f * density, fill)
            fill.color = Tokens.FREE
            canvas.drawCircle(dx.coerceAtMost(side - dot - 1), dy.coerceAtLeast(dot + 1), dot, fill)
        }
        return bitmap
    }

    private fun drawBadge(label: String, tone: Int, night: Boolean): Bitmap {
        text.style = Paint.Style.FILL
        text.textSize = BADGE_SP * density
        val pad = BADGE_PAD_DP * density
        val dot = BADGE_DOT_DP * density
        val gap = 4 * density
        val h = BADGE_H_DP * density
        val border = BADGE_BORDER_DP * density
        val pointer = BADGE_POINTER_DP * density
        val w = max(h, pad + dot + gap + text.measureText(label) + pad)
        val width = (w + 2 * border).toInt() + 1
        val height = (h + 2 * border + pointer + BADGE_GAP_DP * density).toInt() + 1
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = width / 2f
        val pill = RectF(border, border, border + w, border + h)
        // The pointer first, so the pill's border runs across its base.
        fill.color = tone
        canvas.drawPath(Path().apply {
            moveTo(cx - pointer, pill.bottom - border)
            lineTo(cx + pointer, pill.bottom - border)
            lineTo(cx, pill.bottom + pointer)
            close()
        }, fill)
        fill.color = Tokens.paper(night)
        canvas.drawRoundRect(pill, h / 2f, h / 2f, fill)
        stroke.pathEffect = null
        stroke.color = tone
        stroke.strokeWidth = border
        canvas.drawRoundRect(pill, h / 2f, h / 2f, stroke)
        fill.color = tone
        canvas.drawCircle(pill.left + pad + dot / 2f, pill.centerY(), dot / 2f, fill)
        text.color = Tokens.ink(night)
        text.textAlign = Paint.Align.LEFT
        canvas.drawText(label, pill.left + pad + dot + gap, pill.centerY() - (text.descent() + text.ascent()) / 2f, text)
        text.textAlign = Paint.Align.CENTER
        return bitmap
    }

    private fun withAlpha(color: Int, alpha: Float): Int = (color and 0x00FFFFFF) or ((alpha * 255).toInt() shl 24)
}
