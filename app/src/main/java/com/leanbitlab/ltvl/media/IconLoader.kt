package com.leanbitlab.ltvl.media

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.PrefsStore
import java.io.File

/** [seeThrough]: a custom banner with see-through pixels, which goes straight on the wallpaper. */
data class CardImage(val bitmap: Bitmap, val isBanner: Boolean, val seeThrough: Boolean = false)

/** Memory cache, then disk cache, then PackageManager. [load] blocks. */
class IconLoader(
    private val context: Context,
    private val memory: BitmapMemoryCache,
    private val disk: IconDiskCache,
    private val prefs: PrefsStore,
) {

    fun cached(app: AppEntry): CardImage? =
        memory.get(customKey(app))?.let { CardImage(it, true, it.hasAlpha()) }
            ?: memory.get(key(app, true))?.let { CardImage(it, true) }
            ?: memory.get(key(app, false))?.let { CardImage(it, false) }

    fun load(app: AppEntry): CardImage? {
        cached(app)?.let { return it }
        custom(app)?.let { bitmap ->
            memory.put(customKey(app), bitmap)
            return CardImage(bitmap, true, bitmap.hasAlpha())
        }
        val image = listOf(true, false).firstNotNullOfOrNull { banner ->
            disk.get(app.packageName, app.versionCode, banner)?.let { CardImage(it, banner) }
        } ?: render(app)?.let {
            disk.put(app.packageName, app.versionCode, it.bitmap, it.isBanner)
            // Half the memory, as when it is read back from the disk cache.
            if (it.isBanner && !it.bitmap.hasAlpha()) it.copy(bitmap = it.bitmap.copy(Bitmap.Config.RGB_565, false)) else it
        }
        image?.let { memory.put(key(app, it.isBanner), it.bitmap) }
        return image
    }

    /** The user's own banner, if one is set and its file still opens. It only keeps its alpha if that is used. */
    private fun custom(app: AppEntry): Bitmap? {
        val file = prefs.customBanner(app.packageName)?.let(::File)?.takeIf { it.isFile } ?: return null
        return decode(file, Bitmap.Config.RGB_565)?.also { if (it.hasAlpha() && !isSeeThrough(it)) it.setHasAlpha(false) }
    }

    /** After a custom banner was set or cleared. */
    fun forget(packageName: String) {
        memory.snapshot().keys.filter { it.startsWith("${packageName}_") }.forEach { memory.remove(it) }
    }

    private fun key(app: AppEntry, banner: Boolean) = "${app.packageName}_${app.versionCode}_$banner"

    private fun customKey(app: AppEntry) = "${app.packageName}_${app.versionCode}_custom"

    private fun render(app: AppEntry): CardImage? {
        val pm = context.packageManager
        return try {
            val banner = pm.getLeanbackLaunchIntentForPackage(app.packageName)
                ?.component?.let(pm::getActivityBanner)
                ?: pm.getApplicationBanner(app.packageName)
            if (banner != null) CardImage(draw(banner, 320, 180, cover = true), true)
            else CardImage(draw(pm.getApplicationIcon(app.packageName), 192, 192, cover = false), false)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** Keeps the drawable's shape: fits inside the box, or with [cover] fills it for the card to crop, unless a very long shape would make it huge. */
    internal fun draw(drawable: Drawable, maxWidth: Int, maxHeight: Int, cover: Boolean): Bitmap {
        val w = drawable.intrinsicWidth
        val h = drawable.intrinsicHeight
        val sx = maxWidth.toFloat() / w
        val sy = maxHeight.toFloat() / h
        val scale = if (w > 0 && h > 0) (if (cover) minOf(maxOf(sx, sy), 2 * minOf(sx, sy)) else minOf(sx, sy)) else 0f
        val width = if (scale > 0) (w * scale).toInt().coerceAtLeast(1) else maxWidth
        val height = if (scale > 0) (h * scale).toInt().coerceAtLeast(1) else maxHeight
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            drawable.setBounds(0, 0, width, height)
            drawable.draw(Canvas(it))
            if ((drawable as? BitmapDrawable)?.bitmap?.hasAlpha() == false) it.setHasAlpha(false)
        }
    }

    companion object {
        /** Looks at a small copy: many pictures have an alpha channel that they do not use. */
        internal fun isSeeThrough(bitmap: Bitmap): Boolean {
            val small = Bitmap.createScaledBitmap(bitmap, 64, 36, true)
            val pixels = IntArray(64 * 36).also { small.getPixels(it, 0, 64, 0, 0, 64, 36) }
            return pixels.any { Color.alpha(it) < 250 }
        }

        /** Reads an image no larger than a card needs: a photo straight from a camera would not fit in memory. */
        fun decode(file: File, config: Bitmap.Config = Bitmap.Config.ARGB_8888): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val turn = orientation(file)
            return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                inSampleSize = if (sideways(turn)) sampleSize(bounds.outHeight, bounds.outWidth, 640, 1280) else sampleSize(bounds.outWidth, bounds.outHeight, 640, 1280)
                inPreferredConfig = config // ignored for pictures with transparency
            })?.upright(turn)
        }
    }
}
