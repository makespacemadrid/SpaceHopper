package com.mks.hackerspaces.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.core.graphics.scale
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.toBitmap
import com.mks.hackerspaces.data.remote.HttpClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private const val KEEP_MS = 30 * 24 * 60 * 60 * 1000L

/**
 * Images published by spaces reduced to the size they are shown at, kept as PNG files so that they are there without network.
 * The cache directory: the system may empty it and they are downloaded again.
 */
class LogoStore(private val context: Context, private val sizePx: Int, folder: String = "map_logos") {
    private val dir = File(context.cacheDir, folder)

    /** The logo, from disk or downloaded; null if it can't be had. An old copy beats none. */
    suspend fun load(url: String, unsafe: Boolean): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(dir, "${logoKey(url)}-$sizePx.png")
        val stored = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
        if (stored != null && System.currentTimeMillis() - file.lastModified() < KEEP_MS) return@withContext stored
        try {
            val bitmap = download(url, unsafe)?.let { decode(it, unsafe) } ?: return@withContext stored
            dir.mkdirs()
            val tmp = File(dir, "${file.name}.tmp")
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tmp.renameTo(file)
            bitmap
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i("MapLogos", "No logo from $url: $e")
            stored
        }
    }

    private fun download(url: String, unsafe: Boolean): ByteArray? =
        HttpClients.get(unsafe).newCall(Request.Builder().url(url).build()).execute().use { response ->
            val body = response.body
            if (response.isSuccessful) readAtMost(body.source(), body.contentLength()) else null
        }

    private suspend fun decode(bytes: ByteArray, unsafe: Boolean): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (!decodableSize(bounds.outWidth, bounds.outHeight)) return null
        val request = ImageRequest.Builder(context)
            .data(bytes)
            .size(sizePx, sizePx)
            .allowHardware(false)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
        val image = when (val result = HttpClients.imageLoader(context, unsafe).execute(request)) {
            is SuccessResult -> result.image.toBitmap()
            is ErrorResult -> throw result.throwable
        }
        val factor = sizePx.toFloat() / max(image.width, image.height)
        return image.scale(
            (image.width * factor).roundToInt().coerceAtLeast(1),
            (image.height * factor).roundToInt().coerceAtLeast(1),
        )
    }
}
