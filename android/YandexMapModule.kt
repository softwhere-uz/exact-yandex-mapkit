// exact-yandex-mapkit on Android: the package's one extension. It serves the `yandex-map` view, initializes MapKit
// once with the app's key, and forwards each hosted map's activity lifecycle to its MapView.
//
// The key: MapKit takes it in code (`MapKitFactory.setApiKey`), once per process, before the first MapView. Exact's
// Android build checks the package's `config.android.apiKey` (a release build without it is refused
// `yandex-mapkit-key-missing`) but does not hand a package's configuration to its Kotlin, so the app passes the same
// value to the view as `apiKey` (from its data module, read from the same environment variable). Without a key the
// map is still made, so a development build shows the map's frame and Yandex's own key notice instead of crashing,
// and the log says why.
package uz.softwhere.exactyandexmapkit

import android.content.Context
import android.view.View
import com.yandex.mapkit.MapKitFactory
import dev.exact.canvas.ExactExtension
import dev.exact.canvas.ExtensionContext
import dev.exact.canvas.ViewLifecycle
import org.json.JSONObject

class YandexMapModule(context: ExtensionContext) : ExactExtension(context) {
    private val maps = LinkedHashMap<View, OneYandexMap>()

    override fun later(name: String, args: JSONObject, reply: (JSONObject) -> Unit) = reply(JSONObject().put("error", "NotSupportedError"))

    override fun view(tag: String, session: String, id: String, context: Context, props: JSONObject, emit: (String, String) -> Unit): View {
        require(tag == "yandex-map") { "no view $tag" }
        YandexKit.initialize(context.applicationContext, props.optString("apiKey", "").trim(), this.context::log)
        // `texture` picks the map's platform view, which is made once: a later change keeps the first.
        val map = OneYandexMap(id, context, emit, this.context::log, texture = MapProps.from(props).texture)
        maps[map.view] = map
        map.set(props)
        // A view made while the activity is already started gets no START: start it now, as MapKit needs.
        if (this.context.resumed) map.start()
        return map.view
    }

    override fun update(view: View, props: JSONObject) { maps[view]?.set(props) }

    override fun destroyView(view: View) { maps.remove(view)?.destroy() }

    override fun viewLifecycle(view: View, event: ViewLifecycle, state: android.os.Bundle?) {
        val map = maps[view] ?: return
        when (event) {
            ViewLifecycle.START, ViewLifecycle.RESUME -> map.start()
            ViewLifecycle.STOP -> map.stop()
            ViewLifecycle.DESTROY -> map.destroy()
            else -> {}
        }
    }

    override fun resumed() { maps.values.forEach { it.start() } }

    override fun paused() {}
}

/** MapKit's process-wide state: the key, set once, and the factory's start count across every map. */
object YandexKit {
    /** What MapKit is given when the app passes no key: the map is still made and Yandex shows its own notice. */
    private const val NO_KEY = "missing-yandex-mapkit-api-key"
    private var key: String? = null
    private var running = 0

    fun initialize(context: Context, apiKey: String, log: (String) -> Unit) {
        val given = apiKey.ifEmpty { NO_KEY }
        val current = key
        if (current != null) {
            if (current != given) log("yandex-map: MapKit already has a key for this process; a different apiKey takes effect after a restart")
            return
        }
        if (apiKey.isEmpty()) log("yandex-map: no apiKey, so MapKit runs without a key and its tiles will not load; pass the app's YANDEX_MAPKIT_API_KEY")
        MapKitFactory.setApiKey(given)
        MapKitFactory.initialize(context)
        key = given
    }

    fun started() {
        if (running++ == 0) MapKitFactory.getInstance().onStart()
    }

    fun stopped() {
        if (running == 0) return
        if (--running == 0) MapKitFactory.getInstance().onStop()
    }
}
