package tab.aid.design

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_BYTES = 4 * 1024 * 1024
private const val TARGET_PIXELS = 256
private val cache = LruCache<String, ImageBitmap>(16)

/** A small HTTPS-only image loader for avatars. Null while loading and on any failure. */
@Composable
internal fun rememberRemoteImage(url: String?): ImageBitmap? {
    val image by produceState(url?.let { cache.get(it) }, url) {
        value = url?.let { cache.get(it) }
        if (value == null && url != null && url.startsWith("https://")) {
            value = withContext(Dispatchers.IO) { runCatching { load(url) }.getOrNull() }
                ?.also { cache.put(url, it) }
        }
    }
    return image
}

private fun load(url: String): ImageBitmap? {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 10_000
    connection.readTimeout = 10_000
    try {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
        val bytes = connection.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8_192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (out.size() > MAX_BYTES) return null
            }
            out.toByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > TARGET_PIXELS * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    } finally {
        connection.disconnect()
    }
}
