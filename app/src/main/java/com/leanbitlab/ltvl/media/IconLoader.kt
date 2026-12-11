package com.leanbitlab.ltvl.media

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import com.leanbitlab.ltvl.data.AppEntry

data class CardImage(val bitmap: Bitmap, val isBanner: Boolean)

/** Memory cache, then disk cache, then PackageManager. [load] blocks. */
class IconLoader(private val context: Context, private val memory: BitmapMemoryCache, private val disk: IconDiskCache) {

    fun cached(app: AppEntry): CardImage? =
        memory.get(key(app, true))?.let { CardImage(it, true) }
            ?: memory.get(key(app, false))?.let { CardImage(it, false) }

    fun load(app: AppEntry): CardImage? {
        cached(app)?.let { return it }
        val image = listOf(true, false).firstNotNullOfOrNull { banner ->
            disk.get(app.packageName, app.versionCode, banner)?.let { CardImage(it, banner) }
        } ?: render(app)?.also { disk.put(app.packageName, app.versionCode, it.bitmap, it.isBanner) }
        image?.let { memory.put(key(app, it.isBanner), it.bitmap) }
        return image
    }

    private fun key(app: AppEntry, banner: Boolean) = "${app.packageName}_${app.versionCode}_$banner"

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

    /** Keeps the drawable's shape: fits inside the box, or with [cover] fills it for the card to crop. */
    private fun draw(drawable: Drawable, maxWidth: Int, maxHeight: Int, cover: Boolean): Bitmap {
        val w = drawable.intrinsicWidth
        val h = drawable.intrinsicHeight
        val sx = maxWidth.toFloat() / w
        val sy = maxHeight.toFloat() / h
        val scale = if (w > 0 && h > 0) (if (cover) maxOf(sx, sy) else minOf(sx, sy)) else 0f
        val width = if (scale > 0) (w * scale).toInt().coerceAtLeast(1) else maxWidth
        val height = if (scale > 0) (h * scale).toInt().coerceAtLeast(1) else maxHeight
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            drawable.setBounds(0, 0, width, height)
            drawable.draw(Canvas(it))
        }
    }
}
