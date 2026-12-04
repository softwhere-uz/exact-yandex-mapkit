// exact-yandex-mapkit on Android: the markers of one map, in a Yandex ClusterizedPlacemarkCollection (or a plain
// collection when clustering is off), plus the selected marker drawn larger, on top and never clustered.
//
// MapKit holds every listener weakly, so each one is a strong field here. A tap on a marker reports its id and is
// consumed, so it never also reaches the map as a press; a tap on a cluster zooms in to its markers. A marker whose
// `icon` loads later is redrawn in place (`iconLoaded`), without rebuilding the collection.
package uz.softwhere.exactyandexmapkit

import android.graphics.PointF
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
) {
    private companion object {
        const val SELECTED_Z = 100f
    }

    private var clustered: ClusterizedPlacemarkCollection? = null
    private var plain: MapObjectCollection? = null
    private val selection: MapObjectCollection = root.addCollection().also { it.zIndex = SELECTED_Z }
    private var specs: Map<String, MarkerSpec> = emptyMap()
    private val placed = HashMap<String, PlacemarkMapObject>()
    private var styled = false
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
        cluster.appearance.setIcon(if (styled) icons.styledClusterImage(cluster.size, anyFree(cluster), night)
            else icons.clusterImage(cluster.size, clusterColor(cluster)))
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
        // One batch per look, each sharing one image (MarkerIcons.markerImage), rather than ~1,900 single adds.
        val style = IconStyle().setAnchor(PointF(0.5f, 0.5f))
        val looks = LinkedHashMap<ImageProvider, MutableList<MarkerSpec>>()
        for (spec in markers) looks.getOrPut(icons.markerImage(spec, false, night, images.get(spec.icon))) { ArrayList() }.add(spec)
        for ((image, group) in looks) {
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

    /** Draws `id`'s marker selected (or none for ""). */
    fun select(id: String, force: Boolean = false) {
        if (id == selectedId && !force) return
        selectedId = id
        selection.clear()
        val spec = specs[id] ?: return
        val hasLabel = spec.label.isNotEmpty()
        val style = IconStyle().setAnchor(PointF(0.5f, icons.anchorY(true, hasLabel))).setZIndex(SELECTED_Z)
        val placemark = selection.addPlacemark(Point(spec.lat, spec.lng), icons.markerImage(spec, true, night, images.get(spec.icon)), style)
        placemark.userData = spec.id
    }

    /** `src` finished loading: redraws the markers that use it. */
    fun iconLoaded(src: String) {
        val image = images.get(src) ?: return
        val style = IconStyle().setAnchor(PointF(0.5f, 0.5f))
        for (spec in specs.values) {
            if (spec.icon != src) continue
            val placemark = placed[spec.id] ?: continue
            if (placemark.isValid) placemark.setIcon(icons.markerImage(spec, false, night, image), style)
        }
        if (specs[selectedId]?.icon == src) select(selectedId, force = true)
    }

    fun clear() {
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
