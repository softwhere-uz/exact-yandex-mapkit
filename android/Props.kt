// exact-yandex-mapkit on Android: what a `yandex-map` tag's props say, read once per update into plain values.
//
// Exact hands a package view its props as a JSONObject whose values may be strings, numbers or bools (a Contract
// number can arrive as "12" or 12), so every read here is lenient: a value that does not parse is absent, never a
// crash. `markers` is a JSON array of {id, lat, lng, kind, status, label, ring, glyph, icon, look, text, accent};
// `badges` is a JSON array of {id, lat, lng, text, tone}. An entry without an id or finite coordinates is skipped, as is a repeated id.
package uz.softwhere.exactyandexmapkit

import org.json.JSONArray
import org.json.JSONObject

/** One marker the app placed. `label` is read aloud and drawn under the selected marker.
 *
 * A marker with `look: "pin"` is drawn in 0.4's pin look (PinLook.kt): a lozenge on a pointer, filled by `status`,
 * with a bolt, its `text` and, with `accent`, an accent ring. Otherwise, two looks. A marker with none of `ring`, `glyph` and `icon` keeps 0.2's: a ring in `kind`'s colour and a dot in
 * `status`'s. A marker with any of them is drawn in 0.3's: a neutral ring whose style is `ring`
 * (`thin|thick|halo|split`), a centre glyph whose shape is `glyph` (`fill|ring|bar|dashed`, by default the status's
 * own) in `status`'s colour, and, with `icon` (a `data:` or `https:` image), that image inside the ring. */
data class MarkerSpec(
    val id: String,
    val lat: Double,
    val lng: Double,
    val kind: String,
    val status: String,
    val label: String,
    val ring: String = "",
    val glyph: String = "",
    val icon: String = "",
    /** `pin` for 0.4's pin look; anything else keeps the 0.2 or 0.3 look. */
    val look: String = "",
    /** The pin's short text, such as a power ("120"): trimmed, at most PinLook.TEXT_MAX characters. */
    val text: String = "",
    /** The pin's accent ring (ultra-fast chargers). */
    val accent: Boolean = false,
) {
    /** Drawn in 0.4's pin look, which wins over 0.3's fields (`ring`, `glyph` and `icon` are then not drawn). */
    val pin: Boolean get() = look == PinLook.LOOK

    /** Drawn in 0.3's look. */
    val styled: Boolean get() = !pin && (ring.isNotEmpty() || glyph.isNotEmpty() || icon.isNotEmpty())
}

/** One text badge: a small unclustered pill above a point, its dot and border in `tone`'s colour. */
data class BadgeSpec(val id: String, val lat: Double, val lng: Double, val text: String, val tone: String)

/** Every prop of one `yandex-map`, with the defaults the README documents. */
data class MapProps(
    val apiKey: String,
    val lat: Double?,
    val lng: Double?,
    val zoom: Float?,
    val markersJson: String,
    val markersVersion: String,
    val selectedId: String,
    val clustering: Boolean,
    val clusterRadius: Double,
    val clusterMinZoom: Int,
    val showUser: Boolean,
    val night: Boolean,
    val polyline: String,
    val polylineColor: String,
    val polylineDash: Boolean,
    val polylineWidth: Float,
    val badgesJson: String,
    val fitKey: String,
    val fitPadding: Float,
    val logoInset: Float,
    /** Draw into a TextureView (read once, when the view is made: see MapBox). */
    val texture: Boolean,
    val label: String,
) {
    /** The markers `markersJson` names, parsed on demand (only when the markers changed). */
    fun markers(): List<MarkerSpec> = parseMarkers(markersJson)

    /** The badges `badgesJson` names, parsed on demand (only when they changed). */
    fun badges(): List<BadgeSpec> = parseBadges(badgesJson)

    companion object {
        const val DEFAULT_CLUSTER_RADIUS = 50.0
        const val DEFAULT_CLUSTER_MIN_ZOOM = 14
        const val DEFAULT_FIT_PADDING = 48f
        const val DEFAULT_POLYLINE_WIDTH = 5f
        const val MAX_POLYLINE_WIDTH = 24f
        const val BADGE_TEXT_MAX = 24
        const val MAX_LOGO_INSET = 400f

        fun from(props: JSONObject): MapProps = MapProps(
            apiKey = props.text("apiKey").trim(),
            lat = props.number("lat"),
            lng = props.number("lng"),
            zoom = props.number("zoomLevel")?.toFloat(),
            markersJson = props.text("markers"),
            markersVersion = props.text("markersVersion"),
            selectedId = props.text("selectedId"),
            clustering = props.flag("clustering") ?: true,
            clusterRadius = props.number("clusterRadius")?.takeIf { it > 0 } ?: DEFAULT_CLUSTER_RADIUS,
            clusterMinZoom = props.number("clusterMinZoom")?.toInt()?.coerceIn(0, 21) ?: DEFAULT_CLUSTER_MIN_ZOOM,
            showUser = props.flag("showUser") ?: false,
            night = props.flag("night") ?: false,
            polyline = props.text("polyline"),
            polylineColor = props.text("polylineColor"),
            polylineDash = props.flag("polylineDash") ?: false,
            polylineWidth = props.number("polylineWidth")?.toFloat()?.takeIf { it > 0f }?.coerceAtMost(MAX_POLYLINE_WIDTH)
                ?: DEFAULT_POLYLINE_WIDTH,
            badgesJson = props.text("badges"),
            fitKey = props.text("fitKey"),
            fitPadding = props.number("fitPadding")?.toFloat()?.coerceAtLeast(0f) ?: DEFAULT_FIT_PADDING,
            logoInset = props.number("logoInset")?.toFloat()?.coerceIn(0f, MAX_LOGO_INSET) ?: 0f,
            texture = props.flag("texture") ?: false,
            label = props.text("aria-label"),
        )

        fun parseMarkers(json: String): List<MarkerSpec> {
            if (json.isBlank()) return emptyList()
            val list = try { JSONArray(json) } catch (e: Exception) { return emptyList() }
            val out = ArrayList<MarkerSpec>(list.length())
            val seen = HashSet<String>()
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val id = o.text("id")
                val lat = o.number("lat")
                val lng = o.number("lng")
                if (id.isEmpty() || lat == null || lng == null || !seen.add(id)) continue
                out += MarkerSpec(id, lat, lng, o.text("kind"), o.text("status"), o.text("label"),
                    o.text("ring").trim().lowercase(), o.text("glyph").trim().lowercase(), o.text("icon").trim(),
                    o.text("look").trim().lowercase(), PinLook.text(o.text("text")), o.flag("accent") ?: false)
            }
            return out
        }

        fun parseBadges(json: String): List<BadgeSpec> {
            if (json.isBlank()) return emptyList()
            val list = try { JSONArray(json) } catch (e: Exception) { return emptyList() }
            val out = ArrayList<BadgeSpec>(list.length())
            val seen = HashSet<String>()
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val id = o.text("id")
                val lat = o.number("lat")
                val lng = o.number("lng")
                val text = o.text("text").trim().take(BADGE_TEXT_MAX)
                if (id.isEmpty() || lat == null || lng == null || text.isEmpty() || !seen.add(id)) continue
                out += BadgeSpec(id, lat, lng, text, o.text("tone"))
            }
            return out
        }
    }
}

private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key, "")

private fun JSONObject.number(key: String): Double? {
    if (isNull(key)) return null
    return when (val v = opt(key)) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }?.takeIf { it.isFinite() }
}

private fun JSONObject.flag(key: String): Boolean? {
    if (isNull(key)) return null
    return when (val v = opt(key)) {
        is Boolean -> v
        is String -> when (v.trim().lowercase()) { "true", "1" -> true; "false", "0", "" -> false; else -> null }
        is Number -> v.toInt() != 0
        else -> null
    }
}
