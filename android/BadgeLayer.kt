// exact-yandex-mapkit on Android: the text badges of one map (`badges`), in their own collection above the markers and
// below the selected one. Badges are never clustered: an app shows a few (arrival charge at the stops of a route, a
// price), and filters them to the viewport with `cameraChange`'s `bounds` when it has many. A tap on a badge reports
// its id and is consumed.
package uz.softwhere.exactyandexmapkit

import android.graphics.PointF
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.map.IconStyle
import com.yandex.mapkit.map.MapObject
import com.yandex.mapkit.map.MapObjectCollection
import com.yandex.mapkit.map.MapObjectTapListener
import com.yandex.runtime.image.ImageProvider
import java.lang.ref.WeakReference

class BadgeLayer(root: MapObjectCollection, private val icons: MarkerIcons, private val onBadge: (String) -> Unit) {
    private companion object {
        const val BADGE_Z = 50f
    }

    private val collection: MapObjectCollection = root.addCollection().also { it.zIndex = BADGE_Z }

    private val tapListener = MapObjectTapListener { obj: MapObject, _: Point ->
        val id = obj.userData as? String ?: return@MapObjectTapListener false
        onBadge(id)
        true
    }

    init {
        collection.addTapListener(WeakReference(tapListener))
    }

    /** Redraws every badge: called only when `badges` or night mode changed. */
    fun set(badges: List<BadgeSpec>, night: Boolean) {
        collection.clear()
        val style = IconStyle().setAnchor(PointF(0.5f, 1f)).setZIndex(BADGE_Z)
        for (badge in badges) {
            val placemark = collection.addPlacemark(Point(badge.lat, badge.lng), ImageProvider.fromBitmap(icons.badge(badge.text, badge.tone, night)), style)
            placemark.userData = badge.id
        }
    }

    fun clear() = collection.clear()
}
