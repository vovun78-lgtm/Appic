package com.example.appic.utils.publish

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.appic.utils.MediaHelper
import java.io.ByteArrayOutputStream
import java.io.File

class PreparedImage(val bitmap: Bitmap) {
    val width: Int get() = bitmap.width
    val height: Int get() = bitmap.height
}

object PublishImages {

    private const val TAG = "PublishImages"
    const val MAX_PHOTOS = 60

    /** Только фотографии: видео и документы отсеиваются. */
    fun isPhoto(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val f = File(path)
        if (!f.exists() || !f.isFile) return false
        if (MediaHelper.isVideoFile(f)) return false
        if (MediaHelper.isDocumentFile(f)) return false
        val n = f.name.lowercase()
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") ||
                n.endsWith(".webp") || n.endsWith(".gif") || n.endsWith(".bmp")
    }

    fun targetWidth(format: PageFormat): Int =
        if (format == PageFormat.A4) 1000 else 1080

    /** Читает файл, учитывает поворот EXIF, уменьшает до нужной ширины. */
    fun load(path: String, maxWidth: Int): PreparedImage? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var bmp = BitmapFactory.decodeFile(path, opts) ?: return null
            bmp = rotate(path, bmp)

            if (bmp.width > maxWidth) {
                val h = (bmp.height.toFloat() * maxWidth / bmp.width).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bmp, maxWidth, h, true)
                if (scaled !== bmp) bmp.recycle()
                bmp = scaled
            }
            PreparedImage(bmp)
        } catch (e: Throwable) {
            Log.w(TAG, "Не удалось прочитать фото: $path", e)
            null
        }
    }

    private fun rotate(path: String, bmp: Bitmap): Bitmap {
        val degrees = try {
            when (ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (e: Exception) { 0f }
        if (degrees == 0f) return bmp
        return try {
            val m = Matrix().apply { postRotate(degrees) }
            val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (out !== bmp) bmp.recycle()
            out
        } catch (e: Throwable) { bmp }
    }

    fun toJpeg(img: PreparedImage, quality: Int = 88): ByteArray {
        val out = ByteArrayOutputStream()
        img.bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }
}