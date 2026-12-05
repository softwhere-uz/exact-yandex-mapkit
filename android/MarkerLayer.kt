// exact-yandex-mapkit on Android: the markers of one map, in a Yandex ClusterizedPlacemarkCollection (or a plain
// collection when clustering is off), plus the selected marker drawn larger, on top and never clustered.
//
// MapKit holds every listener weakly, so each one is a strong field here. A tap on a marker reports its id and is
// consumed, so it never also reaches the map as a press; a tap on a cluster zooms in to its markers. A marker whose
// `icon` loads later is redrawn in place (`iconLoaded`), without rebuilding the collection.
//
// Pins (`look: "pin"`) are anchored at their pointer's tip. A pin newly selected pops: its icon scale springs from
// 0.82 to 1 in about 0.3 s (PinLook.pop), only on the one selected placemark, and not when animations are off. When
// any marker is a pin, clusters are pin clusters, whose arc is the share of free markers among the cluster's
// placemarks (read through each placemark's user data, its marker id).
package uz.softwhere.exactyandexmapkit

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.PointF
import android.view.animation.LinearInterpolator
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.map.BaseMapObjectCollection
import com.yandex.mapkit.map.PlacemarkMapObject
import com.yandex.mapkit.map.Cluster
import com.yandex.mapkit.map.ClusterListener
import com.yandex.mapkit.map.ClusterTapListener
import com.yandex.mapkit.map.ClusterizedPlacemarkCollection
import com.yandex.mapkit.map.IconStyle
import com.yandex.mapkit.map.MapObject
import com.yandex.mapkit.map.MapObjectCollection
import com.yandex.mapkit.map.MapObjectTapListener
import com.yandex.runtime.image.ImageProvider
import java.lang.ref.WeakReference

class MarkerLayer(
    private val root: MapObjectCollection,
    private val icons: MarkerIcons,
    private val images: IconLoader,
    private val onMarker: (String) -> Unit,
    private val onCluster: (List<Point>) -> Unit,
    /** Whether the person turned animations off (no selection pop then). */
    private val reducedMotion: () -> Boolean = { false },
) {
    private companion object {
        const val SELECTED_Z = 100f
    }

    /** The selection pop's animator, while it runs. */
    private var popping: ValueAnimator? = null

    private var clustered: ClusterizedPlacemarkCollection? = null
    private var plain: MapObjectCollection? = null
    private val selection: MapObjectCollection = root.addCollection().also { it.zIndex = SELECTED_Z }
    private var specs: Map<String, MarkerSpec> = emptyMap()
    private val placed = HashMap<String, PlacemarkMapObject>()
    private var styled = false
    private var pinned = false
    private var radius = MapProps.DEFAULT_CLUSTER_RADIUS
    private var minZoom = MapProps.DEFAULT_CLUSTER_MIN_ZOOM
    private var night = false
    private var selectedId = ""

    private val tapListener = MapObjectTapListener { obj: MapObject, _: Point ->
        val id = obj.userData as? String ?: return@MapObjectTapListener false
        onMarker(id)
        true
    }

    private val clusterTap = ClusterTapListener { cluster: Cluster ->
        onCluster(cluster.placemarks.map { it.geometry })
        true
    }

    private val clusterListener = ClusterListener { cluster: Cluster ->
        cluster.appearance.setIcon(when {
            pinned -> icons.pinClusterImage(cluster.size, freeShare(cluster), night)
            styled -> icons.styledClusterImage(cluster.size, anyFree(cluster), night)
            else -> icons.clusterImage(cluster.size, clusterColor(cluster))
        })
        cluster.addClusterTapListener(WeakReference(clusterTap))
    }

    init {
        selection.addTapListener(WeakReference(tapListener))
    }

    /** Every marker's position, for a camera fit. */
    fun points(): List<Point> = specs.values.map { Point(it.lat, it.lng) }

    /** Rebuilds the placemarks: called only when `markers`, `markersVersion`, clustering or night changed. */
    fun set(markers: List<MarkerSpec>, clustering: Boolean, clusterRadius: Double, clusterMinZoom: Int, nightMode: Boolean) {
        specs = markers.associateBy { it.id }
        styled = markers.any { it.styled }
        pinned = markers.any { it.pin }
        radius = clusterRadius
        minZoom = clusterMinZoom
        night = nightMode
        clear()
        // ClusterizedPlacemarkCollection and MapObjectCollection both declare addPlacemarks, but their common
        // supertype (BaseMapObjectCollection) does not, so each branch hands back its own.
        val placeAll: (List<Point>, ImageProvider, IconStyle) -> List<PlacemarkMapObject>
        val target: BaseMapObjectCollection
        if (clustering) {
            val c = root.addClusterizedPlacemarkCollection(WeakReference(clusterListener)).also { clustered = it }
            placeAll = { points, image, style -> c.addPlacemarks(points, image, style) }
            target = c
        } else {
            val c = root.addCollection().also { plain = it }
            placeAll = { points, image, style -> c.addPlacemarks(points, image, style) }
            target = c
        }
        target.addTapListener(WeakReference(tapListener))
        // One batch per look, each sharing one image (MarkerIcons.markerImage), rather than ~1,900 single adds. A
        // look's anchor is its disc's centre, or a pin's tip.
        val looks = LinkedHashMap<ImageProvider, MutableList<MarkerSpec>>()
        for (spec in markers) looks.getOrPut(icons.markerImage(spec, false, night, images.get(spec.icon))) { ArrayList() }.add(spec)
        for ((image, group) in looks) {
            val style = IconStyle().setAnchor(PointF(0.5f, icons.anchor(group[0], false)))
            val placemarks = placeAll(group.map { Point(it.lat, it.lng) }, image, style)
            group.forEachIndexed { i, spec ->
                val placemark = placemarks[i]
                placemark.userData = spec.id
                placed[spec.id] = placemark
            }
        }
        clustered?.clusterPlacemarks(radius, minZoom)
        select(selectedId, force = true)
    }

    /** Draws `id`'s marker selected (or none for ""). A pin newly selected pops in, unless `force` (a redraw). */
    fun select(id: String, force: Boolean = false) {
        if (id == selectedId && !force) return
        selectedId = id
        popping?.cancel()
        popping = null
        selection.clear()
        val spec = specs[id] ?: return
        val style = IconStyle().setAnchor(PointF(0.5f, icons.anchor(spec, true))).setZIndex(SELECTED_Z)
        val placemark = selection.addPlacemark(Point(spec.lat, spec.lng), icons.markerImage(spec, true, night, images.get(spec.icon)), style)
        placemark.userData = spec.id
        if (spec.pin && !force && !reducedMotion()) pop(placemark, style)
    }

    /** Springs the selected pin's icon scale from PinLook.POP_FROM to 1 (PinLook.pop), on this placemark only, and
     * leaves it at 1. */
    private fun pop(placemark: PlacemarkMapObject, style: IconStyle) {
        placemark.setIconStyle(style.setScale(PinLook.POP_FROM.toFloat()))
        popping = ValueAnimator.ofFloat(0f, PinLook.POP_SECONDS.toFloat()).apply {
            duration = (PinLook.POP_SECONDS * 1000).toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { a ->
                if (placemark.isValid) placemark.setIconStyle(style.setScale(PinLook.pop((a.animatedValue as Float).toDouble()).toFloat()))
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (placemark.isValid) placemark.setIconStyle(style.setScale(1f))
                }
            })
            start()
        }
    }

    /** `src` finished loading: redraws the markers that use it. */
    fun iconLoaded(src: String) {
        val image = images.get(src) ?: return
        val style = IconStyle().setAnchor(PointF(0.5f, 0.5f))
        for (spec in specs.values) {
            if (spec.icon != src || spec.pin) continue // a pin draws no icon
            val placemark = placed[spec.id] ?: continue
            if (placemark.isValid) placemark.setIcon(icons.markerImage(spec, false, night, image), style)
        }
        if (specs[selectedId]?.let { it.icon == src && !it.pin } == true) select(selectedId, force = true)
    }

    fun clear() {
        popping?.cancel()
        popping = null
        clustered?.let { root.remove(it) }
        plain?.let { root.remove(it) }
        clustered = null
        plain = null
        placed.clear()
        selection.clear()
    }

    /** Whether any marker in the cluster is free, for the styled cluster's green dot. */
    private fun anyFree(cluster: Cluster): Boolean = cluster.placemarks.any { p ->
        specs[p.userData as? String]?.let { Tokens.statusClass(it.status) == "free" } == true
    }

    /** The share of the cluster's markers that are free, in twelfths, for a pin cluster's arc. */
    private fun freeShare(cluster: Cluster): Int {
        val placemarks = cluster.placemarks
        val free = placemarks.count { p -> specs[p.userData as? String]?.let { Tokens.statusClass(it.status) == "free" } == true }
        return PinLook.share12(free, placemarks.size)
    }

    /** The ring colour of the kind most of the cluster's markers share. */
    private fun clusterColor(cluster: Cluster): Int {
        val kinds = HashMap<String, Int>()
        for (p in cluster.placemarks) {
            val kind = specs[p.userData as? String]?.kind ?: continue
            kinds[kind] = (kinds[kind] ?: 0) + 1
        }
        return MarkerIcons.kindColor(kinds.maxByOrNull { it.value }?.key ?: "")
    }
}
