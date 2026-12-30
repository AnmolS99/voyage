package com.anmol.voyage.state

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.collection.LruCache
import java.io.File
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The photos added to visits: small JPEGs in the app's own files, on this device
 * only. They are re-encoded on the way in, which also drops the original's
 * location — iOS's `VisitPhotos`.
 */
class VisitPhotos(private val directory: File) {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** Stores a copy of the picked image and returns its name, or null if it can't be read. */
    suspend fun add(resolver: ContentResolver, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val name = "${UUID.randomUUID()}.jpg"
            val image = decode(resolver, uri) ?: return@withContext null
            directory.mkdirs()
            file(name).outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            name
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("VisitPhotos", "Could not add a photo", failure)
            null
        }
    }

    fun exists(name: String): Boolean = file(name).exists()

    fun cached(name: String): Bitmap? = cache[name]

    suspend fun image(name: String): Bitmap? = cached(name) ?: withContext(Dispatchers.IO) {
        BitmapFactory.decodeFile(file(name).path)?.also { cache.put(name, it) }
    }

    /**
     * Deletes the photos no visit uses any more. [minAgeMillis] spares recent
     * ones, which may belong to a visit still being edited.
     */
    suspend fun deleteAllExcept(used: Set<String>, minAgeMillis: Long = 0) = withContext(Dispatchers.IO) {
        val newest = System.currentTimeMillis() - minAgeMillis
        directory.listFiles().orEmpty()
            .filter { it.name !in used && it.lastModified() <= newest }
            .forEach { it.delete() }
    }

    private fun file(name: String) = File(directory, name)

    private fun decode(resolver: ContentResolver, uri: Uri): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = shrink(info.size.width, info.size.height)
                decoder.setTargetSize(scaled(info.size.width, scale), scaled(info.size.height, scale))
            }
        } else {
            decodeLegacy(resolver, uri)
        }

    private fun decodeLegacy(resolver: ContentResolver, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = max(1, max(bounds.outWidth, bounds.outHeight) / MAX_PIXEL_SIZE)
        }
        val image = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val orientation = resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        val scale = shrink(image.width, image.height)
        val matrix = Matrix().apply {
            postScale(scale, scale)
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            }
        }
        return Bitmap.createBitmap(image, 0, 0, image.width, image.height, matrix, true)
    }

    private fun shrink(width: Int, height: Int): Float =
        (MAX_PIXEL_SIZE.toFloat() / max(width, height)).coerceAtMost(1f)

    private fun scaled(length: Int, scale: Float): Int = (length * scale).roundToInt().coerceAtLeast(1)

    companion object {
        const val MAX_PIXEL_SIZE = 1600
        private const val JPEG_QUALITY = 80

        lateinit var shared: VisitPhotos
            private set

        /** The directory is named in the device-transfer rules too (`data_extraction_rules.xml`). */
        fun install(context: Context) {
            shared = VisitPhotos(File(context.filesDir, "visit-photos"))
        }
    }
}
