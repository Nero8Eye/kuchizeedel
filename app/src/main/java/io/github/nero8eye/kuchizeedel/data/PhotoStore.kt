package io.github.nero8eye.kuchizeedel.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/** Stores recipe photos as downscaled JPEG files in the app's private storage. */
class PhotoStore(private val context: Context) {

    val directory: File
        get() = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(name: String): File = File(directory, name)

    /** Decodes the image behind [uri], scales it to at most [MAX_EDGE] px and returns the new file name. */
    fun importFromUri(uri: Uri): String {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val longest = max(w, h)
            if (longest > MAX_EDGE) {
                val scale = MAX_EDGE.toFloat() / longest
                decoder.setTargetSize((w * scale).roundToInt(), (h * scale).roundToInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        return writeJpeg(bitmap)
    }

    /** Copies raw JPEG bytes (from an import) into the photo directory and returns the new file name. */
    fun importBytes(bytes: ByteArray): String {
        val name = "${UUID.randomUUID()}.jpg"
        file(name).writeBytes(bytes)
        return name
    }

    fun delete(name: String?) {
        if (name.isNullOrBlank()) return
        file(name).delete()
    }

    fun loadBitmap(name: String): Bitmap? {
        val f = file(name)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.absolutePath)
    }

    /** A temporary file the system camera can write into. */
    fun newCameraFile(): File {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        return File(dir, "capture_${System.currentTimeMillis()}.jpg")
    }

    private fun writeJpeg(bitmap: Bitmap): String {
        val name = "${UUID.randomUUID()}.jpg"
        file(name).outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        bitmap.recycle()
        return name
    }

    companion object {
        const val MAX_EDGE = 1600
        const val JPEG_QUALITY = 85
    }
}
