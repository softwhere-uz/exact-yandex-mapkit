// exact-yandex-mapkit on Android: marker and cluster icons drawn in code, so a package needs no image assets.
//
// Three marker looks (Props.kt says which a marker gets):
// - 0.2's: a white disc inside a ring in its category's colour (`kind`), with a dot in its status's colour (`status`)
//   at the lower right. A cluster is a disc in the ring colour of its most common kind with its count.
// - 0.3's (Tokens.kt): a paper disc inside a neutral ink ring whose style says the power (`thin`, `thick`, `halo`,
//   `split`), with a centre glyph in the status's colour whose shape repeats the status (`fill`, `ring`, `bar`,
//   `dashed`). With an icon, the icon fills the ring and the glyph moves to the lower right. A cluster is a paper disc
//   with an ink ring and its count, plus a green dot when any of its markers is free.
// - 0.4's pin (`look: "pin"`, PinLook.kt): a lozenge 26 dp tall on a 6 dp pointer whose tip is the anchor, holding a
//   bolt and the marker's `text`. Free and busy pins are filled in their colour; offline and unknown ones are paper
//   with a red border and a bar instead of the bolt, or a grey dashed border. A paper outline, an optional accent
//   ring and a soft shadow are baked into the bitmap. A cluster of pins is a paper disc sized by its count, ringed by
//   an arc for its share of free stations.
// Every way the selected marker is larger and carries its `label` underneath. A badge is a paper pill with a dot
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
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

class MarkerIcons(private val density: Float) {
    companion object {
        private const val MARKER_DP = 30f
        private const val SELECTED_DP = 40f
        private const val CLUSTER_DP = 38f
        private const val RING_FRACTION = 0.16f
        private const val DOT_FRACTION = 0.34f
        private const val LABEL_SP = 12f
        private const val LABEL_MAX = PinLook.CAPTION_MAX
        /** The user's dot: its diameter with the paper ring, and its blue by scheme. */
        private const val USER_DP = 20f
        private const val USER_DAY = 0xFF2A6BF2.toInt()
        private const val USER_NIGHT = 0xFF5B8CFF.toInt()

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

        // 0.4's pin look (PinLook.kt), in dp and sp at scale 1; a selected pin is PinLook.SELECTED_SCALE times this.
        private const val PIN_H_DP = 26f
        private const val PIN_POINTER_DP = 6f
        private const val PIN_POINTER_HALF_DP = 5f
        private const val PIN_PAD_DP = 8f
        private const val PIN_GAP_DP = 3f
        private const val PIN_SP = 12f
        private const val PIN_BOLT_W_DP = 8f
        private const val PIN_BOLT_H_DP = 11f
        private const val PIN_OUTLINE_DP = 2f
        private const val PIN_BORDER_DP = 2f
        private const val PIN_ACCENT_DP = 2f
        private const val PIN_CLUSTER_RING_DP = 3f
        private const val PIN_CLUSTER_SP = 13f
        /** The soft shadow baked into a pin's bitmap (offset y, blur, alpha), and the selected pin's stronger one. */
        private const val PIN_SHADOW_DY = 1f
        private const val PIN_SHADOW_BLUR = 3f
        private const val PIN_SHADOW_ALPHA = 0.25f
        private const val PIN_SELECTED_SHADOW_DY = 3f
        private const val PIN_SELECTED_SHADOW_BLUR = 8f
        private const val PIN_SELECTED_SHADOW_ALPHA = 0.30f

        /** The bolt, in a box [PIN_BOLT_W_DP] by [PIN_BOLT_H_DP] (x, y pairs). */
        private val BOLT = floatArrayOf(4.8f, 0f, 0.4f, 6.4f, 3.7f, 6.4f, 2.9f, 11f, 7.6f, 4.5f, 4.3f, 4.5f, 5.6f, 0f)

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

    // Room for every look of a map: pins multiply statuses by texts and accent, pin clusters tiers by counts and shares.
    private val cache = LruCache<String, Bitmap>(256)
    private val providers = LruCache<String, ImageProvider>(256)
    private var serial = 0
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    /** A pin's text and a pin cluster's count: bold, with tabular figures so "120" and "111" are as wide. */
    private val pinText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT; typeface = Typeface.DEFAULT_BOLD; fontFeatureSettings = "tnum"
    }
    /** A shape filled and stroked at once, so an outline grows it outward evenly and casts a single shadow. */
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL_AND_STROKE; strokeJoin = Paint.Join.ROUND }

    /** The marker's bitmap; its anchor is the disc's centre, which [anchorY] gives as a fraction of the height (a
     * pin's is its pointer's tip: [anchor]).
     * `icon` is the marker's decoded icon, or null while it loads (or when it has none). */
    fun marker(spec: MarkerSpec, selected: Boolean, night: Boolean, icon: Bitmap? = null): Bitmap {
        val key = markerKey(spec, selected, night, icon)
        return cache.get(key) ?: drawLook(spec, selected, night, icon).also { cache.put(key, it) }
    }

    /**
     * The person's own position, drawn small so it never covers a nearby pin: a 14 dp blue dot in a 3 dp paper ring
     * with a soft shadow (MapKit's default is a large 3D arrow or pin). One image per scheme.
     */
    fun userImage(night: Boolean): ImageProvider = provider("user|$night") {
        val side = ceil(USER_DP * density + 4 * density).toInt()
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = side / 2f
        fill.color = if (night) 0xFF1E2126.toInt() else Color.WHITE
        fill.setShadowLayer(2 * density, 0f, density * 0.5f, 0x40000000)
        canvas.drawCircle(c, c, USER_DP * density / 2f, fill)
        fill.clearShadowLayer()
        fill.color = if (night) USER_NIGHT else USER_DAY
        canvas.drawCircle(c, c, USER_DP * density / 2f - 3 * density, fill)
        bitmap
    }

    /** [marker] as MapKit's image, shared by every marker that looks the same. */
    fun markerImage(spec: MarkerSpec, selected: Boolean, night: Boolean, icon: Bitmap? = null): ImageProvider =
        provider(markerKey(spec, selected, night, icon)) { marker(spec, selected, night, icon) }

    private fun markerKey(spec: MarkerSpec, selected: Boolean, night: Boolean, icon: Bitmap?): String {
        val label = if (selected) PinLook.caption(spec.label, LABEL_MAX) else ""
        if (spec.pin) return PinLook.pinKey(Tokens.pinStatus(spec.status), spec.text, spec.accent, selected, night, label)
        if (spec.styled) {
            val ring = Tokens.ring(spec.ring)
            val glyph = Tokens.glyph(spec.glyph, spec.status)
            val tone = Tokens.tone(spec.status)
            return "s|$ring|$glyph|$tone|$selected|$night|$label|${if (icon != null) spec.icon else ""}"
        }
        return "m|${kindColor(spec.kind)}|${statusColor(spec.status)}|$selected|$night|$label"
    }

    private fun drawLook(spec: MarkerSpec, selected: Boolean, night: Boolean, icon: Bitmap?): Bitmap {
        val label = if (selected) PinLook.caption(spec.label, LABEL_MAX) else ""
        if (spec.pin) return drawPin(Tokens.pinStatus(spec.status), spec.text, spec.accent, selected, night, label)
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

    /** Where `spec`'s marker is anchored on its point, as a fraction of its bitmap's height: a pin's pointer tip, or
     * the disc's centre. */
    fun anchor(spec: MarkerSpec, selected: Boolean): Float {
        val hasLabel = selected && spec.label.isNotEmpty()
        return if (spec.pin) pinRows(selected, hasLabel).let { it.tip / it.height } else anchorY(selected, hasLabel)
    }

    /** A pin cluster: paper, the count, and a ring whose arc is the free share, in twelfths ([PinLook.share12]). */
    fun pinCluster(count: Int, share12: Int, night: Boolean): Bitmap {
        val key = PinLook.clusterKey(count, share12, night)
        return cache.get(key) ?: drawPinCluster(count, share12, night).also { cache.put(key, it) }
    }

    /** [pinCluster] as MapKit's image. Its anchor is the centre. */
    fun pinClusterImage(count: Int, share12: Int, night: Boolean): ImageProvider =
        provider(PinLook.clusterKey(count, share12, night)) { pinCluster(count, share12, night) }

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

    // MARK: 0.4's pin look

    /** A pin bitmap's rows, in px: where the lozenge starts ([top]), the pointer's tip ([tip], the anchor), the
     * selected label's top, and the bitmap's height. Room for the accent ring is always kept, so the anchor depends
     * only on selection and label. */
    private class PinRows(val scale: Float, val margin: Float, val side: Float, val top: Float, val tip: Float,
                          val labelTop: Float, val height: Int, val blur: Float, val dy: Float, val shadow: Int)

    private fun pinRows(selected: Boolean, hasLabel: Boolean): PinRows {
        val d = density
        val s = if (selected) PinLook.SELECTED_SCALE else 1f
        val blur = (if (selected) PIN_SELECTED_SHADOW_BLUR else PIN_SHADOW_BLUR) * d
        val dy = (if (selected) PIN_SELECTED_SHADOW_DY else PIN_SHADOW_DY) * d
        val alpha = if (selected) PIN_SELECTED_SHADOW_ALPHA else PIN_SHADOW_ALPHA
        val margin = (PIN_OUTLINE_DP + PIN_ACCENT_DP) * s * d
        val side = blur + d + margin
        val top = side
        val tip = top + (PIN_H_DP + PIN_POINTER_DP) * s * d
        val labelTop = tip + margin + 2 * d
        var bottom = tip + margin + blur + dy + d
        if (hasLabel) bottom = maxOf(bottom, labelTop + labelHeight())
        return PinRows(s, margin, side, top, tip, labelTop, ceil(bottom).toInt(), blur, dy, withAlpha(Color.BLACK, alpha))
    }

    /** A pin's fill, ink (bolt and text), border and glyph, by status: the fill and the glyph both differ, so the
     * status is never colour alone. */
    private class PinInk(val fill: Int, val ink: Int, val border: Int?, val dashed: Boolean, val bar: Boolean)

    private fun pinInk(status: String, night: Boolean): PinInk {
        val surface = if (night) Tokens.PIN_SURFACE_NIGHT else Tokens.PIN_SURFACE
        return when (status) {
            "free" -> PinInk(if (night) Tokens.PIN_FREE_NIGHT else Tokens.PIN_FREE,
                if (night) Tokens.PIN_FREE_INK_NIGHT else Tokens.PIN_FREE_INK, null, false, false)
            "busy" -> PinInk(if (night) Tokens.PIN_BUSY_NIGHT else Tokens.PIN_BUSY, Tokens.PIN_BUSY_INK, null, false, false)
            "offline" -> {
                val red = if (night) Tokens.PIN_OFFLINE_NIGHT else Tokens.PIN_OFFLINE
                PinInk(surface, red, red, false, true)
            }
            "unknown" -> PinInk(surface, if (night) Tokens.PIN_UNKNOWN_INK_NIGHT else Tokens.PIN_UNKNOWN_INK,
                if (night) Tokens.PIN_UNKNOWN_BORDER_NIGHT else Tokens.PIN_UNKNOWN_BORDER, true, false)
            else -> {
                // A `#rrggbb` status fills the pin, with a dark or a white ink by its lightness.
                val c = runCatching { Color.parseColor(status) }.getOrNull() ?: return pinInk("unknown", night)
                val light = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255 > 0.6
                PinInk(c, if (light) Tokens.PIN_CLUSTER_INK else Color.WHITE, null, false, false)
            }
        }
    }

    /** A pin: a lozenge [PIN_H_DP] tall (a circle without text) on a pointer, its tip at [PinRows.tip]. */
    private fun drawPin(status: String, value: String, accent: Boolean, selected: Boolean, night: Boolean, caption: String): Bitmap {
        val rows = pinRows(selected, caption.isNotEmpty())
        val u = rows.scale * density
        val h = PIN_H_DP * u
        pinText.textSize = PIN_SP * u
        val textW = if (value.isEmpty()) 0f else pinText.measureText(value)
        val boltW = PIN_BOLT_W_DP * u
        val content = if (value.isEmpty()) boltW else boltW + PIN_GAP_DP * u + textW
        val w = if (value.isEmpty()) h else maxOf(h, content + 2 * PIN_PAD_DP * u)
        text.textSize = LABEL_SP * density
        val captionW = if (caption.isEmpty()) 0f else text.measureText(caption) + 12 * density
        val width = ceil(maxOf(w + 2 * rows.side, captionW)).toInt()
        val bitmap = Bitmap.createBitmap(width, rows.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = width / 2f
        val shape = pinPath(cx - w / 2f, rows.top, w, h, PIN_POINTER_HALF_DP * u, PIN_POINTER_DP * u)
        val look = pinInk(status, night)
        val outline = PIN_OUTLINE_DP * u
        // The accent ring, then the paper outline: the shape stroked round its edge. The outermost casts the shadow.
        halo.setShadowLayer(rows.blur, 0f, rows.dy, rows.shadow)
        if (accent) {
            halo.color = if (night) Tokens.PIN_ACCENT_NIGHT else Tokens.PIN_ACCENT
            halo.strokeWidth = 2 * (outline + PIN_ACCENT_DP * u)
            canvas.drawPath(shape, halo)
            halo.clearShadowLayer()
        }
        halo.color = if (night) Tokens.PIN_OUTLINE_NIGHT else Tokens.PIN_OUTLINE
        halo.strokeWidth = 2 * outline
        canvas.drawPath(shape, halo)
        halo.clearShadowLayer()
        fill.color = look.fill
        canvas.drawPath(shape, fill)
        look.border?.let {
            stroke.color = it
            stroke.strokeWidth = PIN_BORDER_DP * u
            stroke.strokeJoin = Paint.Join.ROUND
            stroke.pathEffect = if (look.dashed) DashPathEffect(floatArrayOf(3.5f * u, 2.5f * u), 0f) else null
            canvas.drawPath(shape, stroke)
            stroke.pathEffect = null
            stroke.strokeJoin = Paint.Join.MITER
        }
        val cy = rows.top + h / 2f
        val gx = cx - content / 2f
        if (look.bar) drawPinBar(canvas, gx, cy, u, look.ink) else drawBolt(canvas, gx, cy, u, look.ink)
        if (value.isNotEmpty()) {
            pinText.color = look.ink
            canvas.drawText(value, gx + boltW + PIN_GAP_DP * u, cy - (pinText.descent() + pinText.ascent()) / 2f, pinText)
        }
        if (caption.isNotEmpty()) drawLabel(canvas, caption, cx, rows.labelTop, night)
        return bitmap
    }

    /** The lozenge (radius h/2) and its pointer as one outline, so a border or an outline runs round both without a
     * seam. The pointer's base is 2·`half` wide; where it is wider than the lozenge's flat bottom (a circle), its
     * corners sit on the round ends. */
    private fun pinPath(left: Float, top: Float, w: Float, h: Float, half: Float, pointer: Float): Path {
        val r = h / 2f
        val cx = left + w / 2f
        val cy = top + r
        val xl = left + r
        val xr = left + w - r
        val bottom = top + h
        val rightOval = RectF(xr - r, top, xr + r, bottom)
        val leftOval = RectF(xl - r, top, xl + r, bottom)
        val path = Path()
        path.moveTo(xl, top)
        path.lineTo(xr, top)
        val bx = cx + half
        if (bx <= xr) {
            path.arcTo(rightOval, -90f, 180f)
            path.lineTo(bx, bottom)
        } else {
            val dx = bx - xr
            val dy = sqrt(max(0f, r * r - dx * dx))
            path.arcTo(rightOval, -90f, Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 90f)
        }
        path.lineTo(cx, bottom + pointer)
        val lx = cx - half
        if (lx >= xl) {
            path.lineTo(lx, bottom)
            path.lineTo(xl, bottom)
            path.arcTo(leftOval, 90f, 180f)
        } else {
            val dx = xl - lx
            val dy = sqrt(max(0f, r * r - dx * dx))
            val a = 180f - Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
            path.lineTo(lx, cy + dy)
            path.arcTo(leftOval, a, 270f - a)
        }
        path.close()
        return path
    }

    /** The bolt glyph, its box's left edge at `x` and vertical centre at `cy`. */
    private fun drawBolt(canvas: Canvas, x: Float, cy: Float, u: Float, color: Int) {
        val top = cy - PIN_BOLT_H_DP * u / 2f
        val path = Path()
        for (i in BOLT.indices step 2) {
            val px = x + BOLT[i] * u
            val py = top + BOLT[i + 1] * u
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        fill.color = color
        canvas.drawPath(path, fill)
    }

    /** An offline pin's glyph in the bolt's place: a short diagonal bar. */
    private fun drawPinBar(canvas: Canvas, x: Float, cy: Float, u: Float, color: Int) {
        val top = cy - PIN_BOLT_H_DP * u / 2f
        stroke.color = color
        stroke.strokeWidth = 2 * u
        stroke.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x + 1.5f * u, top + 9.5f * u, x + 6.5f * u, top + 1.5f * u, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
    }

    private fun drawPinCluster(count: Int, share12: Int, night: Boolean): Bitmap {
        val d = density
        val dia = PinLook.clusterDiameter(count) * d
        val outline = PIN_OUTLINE_DP * d
        val blur = PIN_SHADOW_BLUR * d
        val dy = PIN_SHADOW_DY * d
        // The same room on every side, so the bitmap's centre (the default anchor) is the disc's.
        val side = ceil(dia + 2 * (outline + blur + dy + d)).toInt()
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = side / 2f
        val r = dia / 2f
        halo.setShadowLayer(blur, 0f, dy, withAlpha(Color.BLACK, PIN_SHADOW_ALPHA))
        halo.color = if (night) Tokens.PIN_OUTLINE_NIGHT else Tokens.PIN_OUTLINE
        halo.strokeWidth = 2 * outline
        canvas.drawCircle(c, c, r, halo)
        halo.clearShadowLayer()
        fill.color = if (night) Tokens.PIN_SURFACE_NIGHT else Tokens.PIN_SURFACE
        canvas.drawCircle(c, c, r, fill)
        val ring = PIN_CLUSTER_RING_DP * d
        stroke.pathEffect = null
        stroke.strokeCap = Paint.Cap.BUTT
        stroke.strokeWidth = ring
        stroke.color = if (night) Tokens.PIN_TRACK_NIGHT else Tokens.PIN_TRACK
        canvas.drawCircle(c, c, r - ring / 2f, stroke)
        if (share12 > 0) {
            stroke.color = if (night) Tokens.PIN_FREE_NIGHT else Tokens.PIN_FREE
            val arc = RectF(c - r + ring / 2f, c - r + ring / 2f, c + r - ring / 2f, c + r - ring / 2f)
            canvas.drawArc(arc, -90f, 360f * share12 / 12f, false, stroke)
        }
        val label = PinLook.countLabel(count)
        pinText.textSize = PIN_CLUSTER_SP * d
        pinText.color = if (night) Tokens.PIN_CLUSTER_INK_NIGHT else Tokens.PIN_CLUSTER_INK
        canvas.drawText(label, c - pinText.measureText(label) / 2f, c - (pinText.descent() + pinText.ascent()) / 2f, pinText)
        return bitmap
    }

    private fun withAlpha(color: Int, alpha: Float): Int = (color and 0x00FFFFFF) or ((alpha * 255).toInt() shl 24)
}
