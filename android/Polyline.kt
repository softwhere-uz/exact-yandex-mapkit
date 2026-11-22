// exact-yandex-mapkit on Android: Google's encoded polyline format at precision 5 (what OSRM, Valhalla and most
// routing APIs return), decoded to MapKit points. A malformed tail ends the line where it breaks.
package uz.softwhere.exactyandexmapkit

import com.yandex.mapkit.geometry.Point

object Polyline5 {
    private const val PRECISION = 1e5

    fun decode(encoded: String): List<Point> {
        val points = ArrayList<Point>()
        var index = 0
        var lat = 0
        var lng = 0
        while (index < encoded.length) {
            val dLat = next(encoded, index) ?: break
            index = dLat.second
            val dLng = next(encoded, index) ?: break
            index = dLng.second
            lat += dLat.first
            lng += dLng.first
            points += Point(lat / PRECISION, lng / PRECISION)
        }
        return points
    }

    /** One zig-zag varint from `at`: its value and the index after it, or null when the string ends inside it. */
    private fun next(s: String, at: Int): Pair<Int, Int>? {
        var result = 0
        var shift = 0
        var i = at
        while (true) {
            if (i >= s.length) return null
            val b = s[i++].code - 63
            if (b < 0 || shift > 30) return null
            result = result or ((b and 0x1f) shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val value = if (result and 1 != 0) (result shr 1).inv() else result shr 1
        return value to i
    }
}
