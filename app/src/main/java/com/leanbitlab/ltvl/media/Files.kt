package com.leanbitlab.ltvl.media

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Log
import java.io.File
import java.io.IOException

/** Fills a temporary file in [dir] and moves it to [target]: a failure leaves the old file, and nothing half-written. */
internal fun replaceFile(target: File, dir: File, fill: (File) -> Unit) {
    val part = File.createTempFile("part", null, dir)
    try {
        fill(part)
        if (!part.renameTo(target)) throw IOException("Cannot replace ${target.name}")
    } finally {
        part.delete()
    }
}

/** How a camera held the picture, as an EXIF orientation. 1, also for a file without one, is upright. */
internal fun orientation(file: File): Int = try {
    ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
} catch (e: IOException) {
    Log.w("Pictures", "No orientation: ${file.name}", e)
    ExifInterface.ORIENTATION_NORMAL
}

/** True if width and height change places. */
internal fun sideways(orientation: Int) = orientation in ExifInterface.ORIENTATION_TRANSPOSE..ExifInterface.ORIENTATION_ROTATE_270

/** The picture turned the way it was taken. Replaces this bitmap. */
internal fun Bitmap.upright(orientation: Int): Bitmap {
    val m = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(270f); m.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(270f)
        else -> return this
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, m, true).also { if (it !== this) recycle() }
}
