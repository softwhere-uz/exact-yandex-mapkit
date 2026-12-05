// exact-yandex-mapkit on Android: one `yandex-map`, its MapKit view, and what it tells the app.
//
// - The camera props (`lat`, `lng`, `zoom`) move the map only when their value changes, and only that prop, so a
//   person's pan is not undone by an unrelated update. The first values place the camera without animation.
// - `fitKey`: each new non-empty value fits the camera to the route polyline, or to the markers when there is no
//   polyline, inset by `fitPadding` dp. A fit asked before the view has a size runs once it has one.
// - `logoInset` lifts Yandex's logo that many dp above the map's bottom edge, for a map that runs under a bar of the
//   app's own (a floating tab bar): the logo stays in view, as Yandex's terms ask.
// - `texture` draws the map into a TextureView instead of MapKit's default SurfaceView, so a `backdrop-filter` over
//   the map (frosted controls) blurs the map's own tiles. Read once, when the view is made.
// - Markers are rebuilt only when `markers`, `markersVersion`, clustering or night mode changed; badges only when
//   `badges` or night mode changed.
// - The route is solid, or dashed with `polylineDash` (an estimated line), `polylineWidth` dp wide.
// - Events are Exact's declared-event messages: `{"exact:event": name, "args": [payload]}`. `cameraChange` comes
//   when the camera comes to rest, whoever moved it, with the visible region's `bounds`; `markerPress` for a tap on
//   a marker; `badgePress` for a tap on a badge; `mapPress` for a tap on the map away from either.
package uz.softwhere.exactyandexmapkit

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.view.MotionEvent
import android.widget.FrameLayout
import com.yandex.mapkit.Animation
import com.yandex.mapkit.MapKitFactory
import com.yandex.mapkit.ScreenPoint
import com.yandex.mapkit.ScreenRect
import com.yandex.mapkit.geometry.BoundingBox
import com.yandex.mapkit.geometry.Geometry
import com.yandex.mapkit.geometry.Point
import com.yandex.mapkit.geometry.Polyline
import com.yandex.mapkit.logo.Padding
import com.yandex.mapkit.map.CameraListener
import com.yandex.mapkit.map.CameraPosition
import com.yandex.mapkit.map.CameraUpdateReason
import com.yandex.mapkit.map.InputListener
import com.yandex.mapkit.map.Map as YandexMap
import com.yandex.mapkit.map.PolylineMapObject
import com.yandex.mapkit.map.MapWindow
import com.yandex.runtime.view.PlatformView
import com.yandex.runtime.view.PlatformViewFactory
import com.yandex.mapkit.user_location.UserLocationLayer
import com.yandex.mapkit.user_location.UserLocationObjectListener
import com.yandex.mapkit.user_location.UserLocationView
import com.yandex.mapkit.layers.ObjectEvent
import com.yandex.mapkit.map.IconStyle
import android.graphics.PointF
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import kotlin.math.roundToLong

/**
 * A map's view: what MapKit's own MapView is (a platform view from MapKit's factory, its MapWindow, its start and
 * stop), made here so the platform view can be chosen. By default it is MapView's, a SurfaceView: a window of its own
 * beneath the app's, which nothing the app paints over the map can sample, so a `backdrop-filter` over it shows only
 * its tint. With [texture] it is MapKit's `movable` view, a TextureView, which the host records with the rest of the
 * page: content over the map then blurs the map itself. It costs a texture copy a frame, so it is asked for.
 *
 * It reserves its pan before a parent scroller can intercept the move that crosses touch slop.
 */
class MapBox(context: Context, texture: Boolean) : FrameLayout(context) {
    // Before Android 12 nothing blurs (no RenderEffect), so the TextureView would cost without a gain there.
    private val platform: PlatformView = PlatformViewFactory.getPlatformView(
        context, if (texture && Build.VERSION.SDK_INT >= 31) setOf(PlatformViewFactory.Attribute.MOVABLE) else emptySet())
    val mapWindow: MapWindow = MapKitFactory.getInstance().createMapWindow(platform)

    init {
        addView(platform.view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** MapView.onStart. */
    fun onStart() { platform.start(); platform.resume() }

    /** MapView.onStop. */
    fun onStop() { platform.pause(); platform.stop() }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        return super.dispatchTouchEvent(event)
    }
}

class OneYandexMap(
    val id: String,
    context: Context,
    private val emit: (String, String) -> Unit,
    private val log: (String) -> Unit,
    texture: Boolean = false,
) {
    private companion object {
        const val MOVE_SECONDS = 0.35f
        const val FIT_SECONDS = 0.5f
        const val DEFAULT_ZOOM = 12f
        const val MAX_FIT_ZOOM = 17f
        const val DEFAULT_ROUTE_COLOR = 0xFF2563EB.toInt()
        /** A dashed route's dash and gap, as multiples of its width. */
        const val DASH = 2.4f
        const val GAP = 1.6f
        /** Yandex's logo margins at `logoInset` 0, in dp. */
        const val LOGO_SIDE = 8f
        const val LOGO_FOOT = 8f
        /** The user's dot sits under every marker (markers 0, the route 10, badges 50, the selection 100). */
        const val USER_Z = -10f
    }

    private val density = context.resources.displayMetrics.density
    private val app = context.applicationContext

    /** The map's view ([MapBox]), drawn into a TextureView with `texture`. */
    val view = MapBox(context, texture)

    private val map: YandexMap get() = view.mapWindow.map
    private val icons = MarkerIcons(density)
    private val images: IconLoader = IconLoader((MarkerIcons.ICON_DP * density).toInt(), log, ::iconLoaded)
    private val markers: MarkerLayer = MarkerLayer(map.mapObjects, icons, images, ::markerTapped, ::clusterTapped) {
        // Developer options' "Animator duration scale" off, which is also where Remove animations lands.
        Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    private val badges: BadgeLayer = BadgeLayer(map.mapObjects, icons, ::badgeTapped)
    private var route: PolylineMapObject? = null
    private var routePoints: List<Point> = emptyList()
    private var userLayer: UserLocationLayer? = null
    private var props: MapProps? = null
    private var pendingFit = false
    private var started = false

    private val cameraListener = CameraListener { _: YandexMap, position: CameraPosition, _: CameraUpdateReason, finished: Boolean ->
        if (finished) send("cameraChange", JSONObject().put("lat", round(position.target.latitude, 6))
            .put("lng", round(position.target.longitude, 6)).put("zoom", round(position.zoom.toDouble(), 3)).put("bounds", bounds()))
    }

    private val inputListener = object : InputListener {
        override fun onMapTap(map: YandexMap, point: Point) {
            send("mapPress", JSONObject().put("lat", round(point.latitude, 6)).put("lng", round(point.longitude, 6)))
        }
        override fun onMapLongTap(map: YandexMap, point: Point) {}
    }

    init {
        map.addCameraListener(WeakReference(cameraListener))
        map.addInputListener(WeakReference(inputListener))
        view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> if (pendingFit && v.width > 0 && v.height > 0) fit() }
    }

    fun set(json: JSONObject) {
        val next = MapProps.from(json)
        val prev = props
        props = next
        val first = prev == null
        if (first || prev?.night != next.night) map.isNightModeEnabled = next.night
        moveCamera(prev, next)
        if (first || prev?.markersJson != next.markersJson || prev.markersVersion != next.markersVersion ||
            prev.clustering != next.clustering || prev.clusterRadius != next.clusterRadius ||
            prev.clusterMinZoom != next.clusterMinZoom || prev.night != next.night) {
            markers.set(next.markers(), next.clustering, next.clusterRadius, next.clusterMinZoom, next.night)
        }
        markers.select(next.selectedId)
        if (first || prev?.badgesJson != next.badgesJson || prev.night != next.night) badges.set(next.badges(), next.night)
        if (first || prev?.polyline != next.polyline || prev.polylineColor != next.polylineColor ||
            prev.polylineDash != next.polylineDash || prev.polylineWidth != next.polylineWidth) drawRoute(next)
        if (first || prev?.showUser != next.showUser) applyUser(next.showUser)
        if (first || prev?.logoInset != next.logoInset) {
            // MapKit takes the logo's padding in pixels.
            map.logo.setPadding(Padding((LOGO_SIDE * density).toInt(), ((next.logoInset + LOGO_FOOT) * density).toInt()))
        }
        if (next.fitKey.isNotEmpty() && next.fitKey != prev?.fitKey) { pendingFit = true; fit() }
        if (next.label.isNotEmpty()) view.contentDescription = next.label
    }

    fun start() {
        if (started) return
        started = true
        YandexKit.started()
        view.onStart()
        props?.let { if (it.showUser) applyUser(true) } // permission may have been granted while stopped
    }

    fun stop() {
        if (!started) return
        started = false
        view.onStop()
        YandexKit.stopped()
    }

    fun destroy() {
        stop()
        markers.clear()
        badges.clear()
        images.close()
        userLayer?.isVisible = false
    }

    private fun moveCamera(prev: MapProps?, next: MapProps) {
        val first = prev == null
        val lat = next.lat.takeIf { first || it != prev?.lat }
        val lng = next.lng.takeIf { first || it != prev?.lng }
        val zoom = next.zoom.takeIf { first || it != prev?.zoom }
        if (lat == null && lng == null && zoom == null) return
        val current = map.cameraPosition
        val target = Point(lat ?: current.target.latitude, lng ?: current.target.longitude)
        val position = CameraPosition(target, zoom ?: if (first) DEFAULT_ZOOM else current.zoom, current.azimuth, current.tilt)
        if (first) map.move(position) else map.move(position, Animation(Animation.Type.SMOOTH, MOVE_SECONDS), null)
    }

    private fun drawRoute(next: MapProps) {
        routePoints = if (next.polyline.isBlank()) emptyList() else Polyline5.decode(next.polyline.trim())
        if (routePoints.size < 2) {
            route?.let { map.mapObjects.remove(it) }
            route = null
            return
        }
        val line = route ?: map.mapObjects.addPolyline().also { route = it }
        line.geometry = Polyline(routePoints)
        line.setStrokeColor(runCatching { Color.parseColor(next.polylineColor) }.getOrDefault(DEFAULT_ROUTE_COLOR))
        line.strokeWidth = next.polylineWidth
        line.outlineColor = Color.WHITE
        line.outlineWidth = 1.5f
        // 0 is MapKit's solid line: set both every time, so a line that was dashed does not stay dashed.
        line.dashLength = if (next.polylineDash) next.polylineWidth * DASH else 0f
        line.gapLength = if (next.polylineDash) next.polylineWidth * GAP else 0f
        line.zIndex = 10f
    }

    private fun applyUser(show: Boolean) {
        val allowed = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (show && !allowed) log("map $id: showUser without a location permission, so no user location")
        if (!show || !allowed) { userLayer?.isVisible = false; return }
        val layer = userLayer ?: MapKitFactory.getInstance().createUserLocationLayer(view.mapWindow).also {
            userLayer = it
            it.setObjectListener(WeakReference<UserLocationObjectListener>(userListener))
        }
        layer.isVisible = true
        layer.isHeadingModeActive = false
    }

    /**
     * MapKit's own user icon is a large 3D arrow (or pin) drawn over the markers, so it hid the pins nearest the
     * driver. It is redrawn as a small dot ([MarkerIcons.userImage]) under the markers, flat on the map, with a
     * quiet accuracy circle. MapKit holds the listener weakly, so it is a field.
     */
    private val userListener = object : UserLocationObjectListener {
        override fun onObjectAdded(userView: UserLocationView) = styleUser(userView)
        override fun onObjectRemoved(userView: UserLocationView) {}
        override fun onObjectUpdated(userView: UserLocationView, event: ObjectEvent) = styleUser(userView)
    }

    private fun styleUser(userView: UserLocationView) {
        val night = props?.night == true
        val image = icons.userImage(night)
        val style = IconStyle().setAnchor(PointF(0.5f, 0.5f)).setFlat(true).setZIndex(USER_Z)
        userView.arrow.setIcon(image, style)
        userView.pin.setIcon(image, style)
        userView.arrow.zIndex = USER_Z
        userView.pin.zIndex = USER_Z
        userView.accuracyCircle.fillColor = if (night) 0x1F5B8CFF else 0x1A2A6BF2
        userView.accuracyCircle.strokeWidth = 0f
        userView.accuracyCircle.zIndex = USER_Z - 1
    }

    /** Fits the camera to the route, else the markers; waits for a size when the view has none yet. */
    private fun fit() {
        val p = props ?: return
        if (view.width <= 0 || view.height <= 0) return
        pendingFit = false
        val points = routePoints.ifEmpty { markers.points() }
        if (points.isEmpty()) return
        val current = map.cameraPosition
        val target = if (points.size == 1) {
            CameraPosition(points[0], maxOf(current.zoom, DEFAULT_ZOOM), current.azimuth, current.tilt)
        } else {
            val box = BoundingBox(Point(points.minOf { it.latitude }, points.minOf { it.longitude }),
                Point(points.maxOf { it.latitude }, points.maxOf { it.longitude }))
            val fitted = map.cameraPosition(Geometry.fromBoundingBox(box), focus(p.fitPadding), current.azimuth, current.tilt)
            if (fitted.zoom > MAX_FIT_ZOOM) CameraPosition(fitted.target, MAX_FIT_ZOOM, fitted.azimuth, fitted.tilt) else fitted
        }
        map.move(target, Animation(Animation.Type.SMOOTH, FIT_SECONDS), null)
    }

    /** The view inset by `padding` dp, kept strictly inside the window as MapKit requires. */
    private fun focus(padding: Float): ScreenRect {
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        val inset = padding * density
        val left = inset.coerceIn(0f, w - 2f)
        val top = inset.coerceIn(0f, h - 2f)
        return ScreenRect(ScreenPoint(left, top), ScreenPoint((w - inset).coerceIn(left + 1f, w - 1f), (h - inset).coerceIn(top + 1f, h - 1f)))
    }

    private fun markerTapped(markerId: String) {
        log("map $id: markerPress $markerId")
        send("markerPress", JSONObject().put("id", markerId))
    }

    private fun clusterTapped(points: List<Point>) {
        if (points.isEmpty()) return
        val current = map.cameraPosition
        val box = BoundingBox(Point(points.minOf { it.latitude }, points.minOf { it.longitude }),
            Point(points.maxOf { it.latitude }, points.maxOf { it.longitude }))
        val fitted = if (view.width > 2 && view.height > 2) map.cameraPosition(Geometry.fromBoundingBox(box), focus(MapProps.DEFAULT_FIT_PADDING), current.azimuth, current.tilt)
            else map.cameraPosition(Geometry.fromBoundingBox(box))
        val zoom = maxOf(fitted.zoom, current.zoom + 1f).coerceAtMost(MAX_FIT_ZOOM + 2f)
        map.move(CameraPosition(fitted.target, zoom, current.azimuth, current.tilt), Animation(Animation.Type.SMOOTH, FIT_SECONDS), null)
    }

    private fun iconLoaded(src: String) = markers.iconLoaded(src)

    private fun badgeTapped(badgeId: String) {
        log("map $id: badgePress $badgeId")
        send("badgePress", JSONObject().put("id", badgeId))
    }

    /** The visible region's bounding box, `{n, s, e, w}` in degrees. */
    private fun bounds(): JSONObject {
        val r = map.visibleRegion
        val corners = listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight)
        return JSONObject().put("n", round(corners.maxOf { it.latitude }, 6)).put("s", round(corners.minOf { it.latitude }, 6))
            .put("e", round(corners.maxOf { it.longitude }, 6)).put("w", round(corners.minOf { it.longitude }, 6))
    }

    private fun send(event: String, payload: JSONObject) =
        emit("message", JSONObject().put("exact:event", event).put("args", JSONArray().put(payload)).toString())

    private fun round(v: Double, places: Int): Double = Math.pow(10.0, places.toDouble()).let { k -> (v * k).roundToLong() / k }
}
