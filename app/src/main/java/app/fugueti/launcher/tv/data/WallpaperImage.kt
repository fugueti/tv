package app.fugueti.launcher.tv.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.InputStream

/** Part of a picture (in its stored pixels, before the EXIF rotation) that covers the screen. */
internal data class Crop(val x: Int, val y: Int, val width: Int, val height: Int)

/** The centered part of a [w] × [h] picture with the shape of [targetW] × [targetH]. */
internal fun coverCrop(w: Int, h: Int, targetW: Int, targetH: Int): Crop {
    val wide = w.toLong() * targetH > h.toLong() * targetW
    val cw = if (wide) (h.toLong() * targetW / targetH).toInt().coerceAtLeast(1) else w
    val ch = if (wide) h else (w.toLong() * targetH / targetW).toInt().coerceAtLeast(1)
    return Crop((w - cw) / 2, (h - ch) / 2, cw, ch)
}

/**
 * inSampleSize for a [w] × [h] picture: the crop stays at least as large as the target, except when
 * the whole picture would still decode above [maxPixels] (a tall photo, a panorama).
 */
internal fun coverSample(w: Int, h: Int, targetW: Int, targetH: Int, maxPixels: Int): Int {
    val crop = coverCrop(w, h, targetW, targetH)
    var sample = 1
    while (crop.width / (sample * 2) >= targetW || w.toLong() * h / (sample.toLong() * sample) > maxPixels) sample *= 2
    return sample
}

/**
 * The picture upright (EXIF), cropped to the shape of [targetW] × [targetH] like the wallpaper is
 * drawn, and scaled down to that size (never up); null when it is not an image.
 */
internal fun decodeCover(targetW: Int, targetH: Int, maxPixels: Int, open: () -> InputStream): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val degrees = runCatching {
        open().use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
    }.getOrDefault(0)
    // Stored sideways: the target turns with it.
    val sideways = degrees % 180 != 0
    val tw = if (sideways) targetH else targetW
    val th = if (sideways) targetW else targetH
    val options = BitmapFactory.Options().apply { inSampleSize = coverSample(bounds.outWidth, bounds.outHeight, tw, th, maxPixels) }
    val raw = open().use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    val crop = coverCrop(raw.width, raw.height, tw, th)
    val scale = minOf(1f, tw.toFloat() / crop.width)
    val matrix = Matrix().apply { postScale(scale, scale); postRotate(degrees.toFloat()) }
    val out = Bitmap.createBitmap(raw, crop.x, crop.y, crop.width, crop.height, matrix, true)
    if (out !== raw) raw.recycle()
    return out
}

/** Decode limit: 16 MP (64 MB for a moment), half that on low-RAM TVs. */
internal fun maxDecodePixels(lowRam: Boolean) = if (lowRam) 8_000_000 else 16_000_000
