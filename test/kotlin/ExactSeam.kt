// The part of Exact's Android package seam (host/android/canvas/…/Extensions.kt and HostedLifecycle.kt) that
// android/YandexMapModule.kt uses, with the same signatures, so test/kotlin.sh compiles the Android half without the
// rest of Exact's host. Copied from Exact main at 94c10cb9 (December 2026); update it with the seam.
package dev.exact.canvas

import android.content.Context
import org.json.JSONObject

enum class ViewLifecycle { CREATE, START, RESUME, PAUSE, STOP, DESTROY, SAVE_INSTANCE_STATE, LOW_MEMORY }

class ExtensionContext {
    val resumed: Boolean get() = false
    fun log(line: String) {}
}

abstract class ExactExtension(val context: ExtensionContext) {
    abstract fun later(name: String, args: JSONObject, reply: (JSONObject) -> Unit)
    open fun resumed() {}
    open fun paused() {}
    open fun view(tag: String, session: String, id: String, context: Context, props: JSONObject, emit: (String, String) -> Unit): android.view.View =
        throw UnsupportedOperationException(tag)
    open fun update(view: android.view.View, props: JSONObject) {}
    open fun destroyView(view: android.view.View) {}
    open fun viewLifecycle(view: android.view.View, event: ViewLifecycle, state: android.os.Bundle?) {}
}
