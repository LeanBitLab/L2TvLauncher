package com.leanbitlab.ltvl.ui

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.media.IconLoader
import com.leanbitlab.ltvl.media.replaceFile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Picking the wallpaper and the banners from the home screen.

/** A gradient replaces any picture, which would otherwise stay on top of it. */
fun LauncherActivity.setBackdrop(id: String) {
    File(filesDir, "wallpaper").delete() // the day and night pictures stay for when that mode is turned on again
    app.prefs.gradientId = id
    app.prefs.timeBasedWallpaper = false
    app.wallpaper.release()
    loadWallpaper()
}

fun LauncherActivity.pickBanner(packageName: String) {
    bannerFor = packageName
    val pick = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
    if (!startPicker(pick, REQUEST_BANNER)) listPictures(REQUEST_BANNER)
}

/** Opens a file picker. False if the TV has none, or only the stand-in of Android TV, which shows an error and returns nothing. */
fun LauncherActivity.startPicker(pick: Intent, request: Int): Boolean {
    if (pick.resolveActivity(packageManager)?.packageName.orEmpty().endsWith(".frameworkpackagestubs")) return false
    return try {
        @Suppress("DEPRECATION")
        startActivityForResult(pick, request)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** Blocks. Copies the picked picture to [to], and throws if it cannot be shown. */
private fun LauncherActivity.copyPicture(uri: Uri, to: File): Bitmap {
    (contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot open"))
        .use { input -> to.outputStream().use { input.copyTo(it) } }
    return IconLoader.decode(to) ?: throw java.io.IOException("Not an image")
}

fun LauncherActivity.setBanner(packageName: String, uri: Uri) {
    scope.launch {
        val saved = withContext(app.iconDispatcher) {
            runCatching {
                val target = File(filesDir, "custom_banner_${packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.png")
                replaceFile(target, cacheDir) { part ->
                    val bitmap = copyPicture(uri, part)
                    check(part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) })
                }
                app.prefs.setCustomBanner(packageName, target.path)
            }
        }
        if (saved.isFailure) failed() else bannersChanged(packageName)
    }
}

fun LauncherActivity.hasCustomBanner(packageName: String) = app.prefs.customBanner(packageName) != null

fun LauncherActivity.clearBanner(packageName: String) {
    // Only our own copy: the stored path is a setting, never trusted to point elsewhere.
    app.prefs.customBanner(packageName)?.let { File(it).takeIf { f -> f.canonicalFile.parentFile == filesDir.canonicalFile }?.delete() }
    app.prefs.setCustomBanner(packageName, null)
    bannersChanged(packageName)
}

private fun LauncherActivity.bannersChanged(packageName: String) {
    app.iconLoader.forget(packageName)
    restyle() // rebinds every card
}

fun LauncherActivity.pickPicture(target: String) {
    pictureTarget = target
    val pick = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
    if (!startPicker(pick, REQUEST_PICTURE)) listPictures(REQUEST_PICTURE)
}

fun LauncherActivity.setPicture(uri: Uri) {
    val target = pictureTarget
    scope.launch {
        val result = withContext(app.iconDispatcher) {
            runCatching { replaceFile(File(filesDir, target), cacheDir) { copyPicture(uri, it).recycle() } }
        }
        if (result.isFailure) { failed(); return@launch } // the old picture and mode stay
        if (target == "wallpaper") app.prefs.timeBasedWallpaper = false
        app.wallpaper.release()
        loadWallpaper()
    }
}

private const val MAX_PICTURES = 60 // the drawer builds every row at once

private val PICTURES_PERMISSION =
    if (Build.VERSION.SDK_INT >= 33) "android.permission.READ_MEDIA_IMAGES" else "android.permission.READ_EXTERNAL_STORAGE"

/** For TVs without a file picker: the newest pictures in Android's own index, which covers the shared storage and most USB sticks. */
fun LauncherActivity.listPictures(request: Int) {
    if (ContextCompat.checkSelfPermission(this, PICTURES_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
        if (Build.VERSION.SDK_INT >= 23) askPermission(PICTURES_PERMISSION, request)
        return
    }
    picturesJob?.cancel()
    picturesJob = scope.launch {
        val found = withContext(app.iconDispatcher) { queryPictures() }
        if (found.isEmpty()) {
            Toast.makeText(this@listPictures, R.string.no_pictures, Toast.LENGTH_LONG).show()
            return@launch
        }
        val density = resources.displayMetrics.density
        val size = Size((64 * density).toInt(), (36 * density).toInt())
        val thumbs = found.map { Thumb().apply { setBounds(0, 0, size.width, size.height) } }
        menu(this@listPictures, getString(R.string.picture), found.map { (uri, name) -> name to { usePicture(request, uri) } }, icons = thumbs)
        for ((i, thumb) in thumbs.withIndex()) {
            if ((thumb.callback as? View)?.isShown != true) break // the page was closed
            thumb.picture = withContext(app.iconDispatcher) { thumbnail(found[i].first, size) }
        }
    }
}

fun LauncherActivity.usePicture(request: Int, uri: Uri) {
    if (request == REQUEST_BANNER) bannerFor?.let { setBanner(it, uri) } else setPicture(uri)
}

/** Blocks. */
private fun LauncherActivity.queryPictures(): List<Pair<Uri, String>> {
    val all = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val columns = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
    return contentResolver.query(all, columns, null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { rows ->
        buildList { while (size < MAX_PICTURES && rows.moveToNext()) add(ContentUris.withAppendedId(all, rows.getLong(0)) to rows.getString(1).orEmpty()) }
    }.orEmpty()
}

/** Blocks. Null if Android cannot make one: the row then keeps its name only. */
@Suppress("DEPRECATION")
private fun LauncherActivity.thumbnail(uri: Uri, size: Size): Bitmap? = try {
    val picture = if (Build.VERSION.SDK_INT >= 29) contentResolver.loadThumbnail(uri, size, null)
    else MediaStore.Images.Thumbnails.getThumbnail(contentResolver, ContentUris.parseId(uri), MediaStore.Images.Thumbnails.MINI_KIND, null)
    ThumbnailUtils.extractThumbnail(picture, size.width, size.height, ThumbnailUtils.OPTIONS_RECYCLE_INPUT)
} catch (e: java.io.IOException) {
    Log.w("Pictures", "No thumbnail for $uri", e)
    null
}

/** A grey box until [picture] is there. */
private class Thumb : ColorDrawable(0x33FFFFFF) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    var picture: Bitmap? = null
        set(value) { field = value; invalidateSelf() }

    override fun draw(canvas: Canvas) {
        val shown = picture
        if (shown == null) super.draw(canvas) else canvas.drawBitmap(shown, null, bounds, paint)
    }
}
