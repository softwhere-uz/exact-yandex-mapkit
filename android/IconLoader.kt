// exact-yandex-mapkit on Android: marker icons (logo pins) from a marker's `icon`, decoded once per source.
//
// - `data:image/…;base64,…` decodes at once.
// - `https://…` downloads on a background thread (5 s timeouts, at most 1 MB) and reports back on the main thread,
//   so the marker first draws without its icon and is redrawn with it.
// - Any other scheme, a failed download or bytes that are not an image leave the marker without an icon; the log
//   says why, once per source.
// Each image is decoded down to about the selected marker's size, and at most MAX_ICONS are kept.
package uz.softwhere.exactyandexmapkit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class IconLoader(private val sidePx: Int, private val log: (String) -> Unit, private val loaded: (String) -> Unit) {
    private companion object {
        const val MAX_ICONS = 128
        const val MAX_BYTES = 1 shl 20
        const val TIMEOUT_MS = 5000
        const val THREADS = 2
    }

    /** Decoded icons by source; a null value is a source that failed, so it is not tried again. */
    private val done = object : LinkedHashMap<String, Bitmap?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap?>): Boolean = size > MAX_ICONS
    }
    private val pending = HashSet<String>()
    private val main = Handler(Looper.getMainLooper())
    private var pool: ExecutorService? = null
    private var closed = false

    /** The icon for `src` if it is ready; otherwise null, and an `https` source starts loading. */
    fun get(src: String): Bitmap? {
        if (src.isEmpty() || closed) return null
        if (done.containsKey(src)) return done[src]
        if (src.startsWith("data:")) return decodeData(src).also { finish(src, it) }
        if (!src.startsWith("https://")) { finish(src, null); return null }
        if (pending.add(src)) {
            val workers = pool ?: Executors.newFixedThreadPool(THREADS).also { pool = it }
            workers.execute {
                val bitmap = runCatching { fetch(src) }.getOrNull()
                main.post {
                    pending.remove(src)
                    if (closed) return@post
                    finish(src, bitmap)
                    if (bitmap != null) loaded(src)
                }
            }
        }
        return null
    }

    fun close() {
        closed = true
        pool?.shutdownNow()
        pool = null
        done.clear()
        pending.clear()
    }

    private fun finish(src: String, bitmap: Bitmap?) {
        if (bitmap == null) log("yandex-map: marker icon ${src.take(60)} could not be loaded; the marker is drawn without it")
        done[src] = bitmap
    }

    private fun decodeData(src: String): Bitmap? {
        val comma = src.indexOf(',')
        if (comma < 0 || !src.substring(0, comma).endsWith(";base64")) return null
        val bytes = runCatching { Base64.decode(src.substring(comma + 1), Base64.DEFAULT) }.getOrNull() ?: return null
        return decode(bytes)
    }

    private fun fetch(src: String): Bitmap? {
        val connection = URL(src).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = true
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            if (connection.url.protocol != "https") return null
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) return null
                }
            }
            return decode(out.toByteArray())
        } finally {
            connection.disconnect()
        }
    }

    /** Decodes `bytes`, sampled down so its shorter side is about [sidePx]. */
    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= sidePx) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
