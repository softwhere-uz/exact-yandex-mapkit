// exact-yandex-mapkit on Android: what a `yandex-map` tag's props say, read once per update into plain values.
//
// Exact hands a package view its props as a JSONObject whose values may be strings, numbers or bools (a Contract
// number can arrive as "12" or 12), so every read here is lenient: a value that does not parse is absent, never a
// crash. `markers` is a JSON array of {id, lat, lng, kind, status, label}; an entry without an id or finite
// coordinates is skipped.
package uz.softwhere.exactyandexmapkit

import org.json.JSONArray
import org.json.JSONObject

/** One marker the app placed. `kind` picks the ring's colour, `status` the dot's, `label` is read aloud and drawn
 * under the selected marker. */
data class MarkerSpec(val id: String, val lat: Double, val lng: Double, val kind: String, val status: String, val label: String)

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
    val fitKey: String,
    val fitPadding: Float,
    val label: String,
) {
    /** The markers `markersJson` names, parsed on demand (only when the markers changed). */
    fun markers(): List<MarkerSpec> = parseMarkers(markersJson)

    companion object {
        const val DEFAULT_CLUSTER_RADIUS = 50.0
        const val DEFAULT_CLUSTER_MIN_ZOOM = 14
        const val DEFAULT_FIT_PADDING = 48f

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
            fitKey = props.text("fitKey"),
            fitPadding = props.number("fitPadding")?.toFloat()?.coerceAtLeast(0f) ?: DEFAULT_FIT_PADDING,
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
                out += MarkerSpec(id, lat, lng, o.text("kind"), o.text("status"), o.text("label"))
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
