package com.leanbitlab.ltvl.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi

const val WATCH_PERMISSION = "android.permission.READ_TV_LISTINGS"

data class WatchProgram(
    val id: Long,
    val packageName: String,
    val title: String,
    val description: String,
    val position: Long,
    val duration: Long,
    val engaged: Long,
    val intentUri: String,
    val posterUri: String,
) {
    val progress: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
}

/** What the row shows, newest first. [hideAt] is a percentage watched, 0 keeps everything. */
fun visiblePrograms(
    programs: List<WatchProgram>,
    hiddenPackages: Set<String>,
    hiddenIds: Set<String>,
    hideAt: Int,
    max: Int,
): List<WatchProgram> = programs
    .filter { it.packageName !in hiddenPackages && it.id.toString() !in hiddenIds }
    .filter { hideAt <= 0 || it.duration <= 0 || it.progress < hideAt / 100f }
    .sortedWith(compareByDescending<WatchProgram> { it.engaged }.thenByDescending { it.id })
    .let { if (max > 0) it.take(max) else it }

fun canReadWatchNext(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
    context.checkSelfPermission(WATCH_PERMISSION) == PackageManager.PERMISSION_GRANTED

@RequiresApi(Build.VERSION_CODES.O)
fun queryWatchNext(context: Context): List<WatchProgram> = try {
    val result = mutableListOf<WatchProgram>()
    context.contentResolver.query(TvContract.WatchNextPrograms.CONTENT_URI, null, null, null, null)?.use { c ->
        // Looked up by name: TV vendors leave columns out.
        fun text(name: String) = c.getColumnIndex(name).let { if (it < 0) "" else c.getString(it).orEmpty() }
        fun number(name: String) = c.getColumnIndex(name).let { if (it < 0) 0L else c.getLong(it) }
        while (result.size < 100 && c.moveToNext()) {
            val episode = text(TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE)
            val title = text(TvContract.WatchNextPrograms.COLUMN_TITLE).ifEmpty { episode }
            val engaged = number(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS)
            result += WatchProgram(
                id = number(TvContract.WatchNextPrograms._ID),
                packageName = text(TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME),
                title = title,
                description = listOf(
                    text(TvContract.WatchNextPrograms.COLUMN_SHORT_DESCRIPTION),
                    text(TvContract.WatchNextPrograms.COLUMN_LONG_DESCRIPTION),
                    episode,
                ).firstOrNull { it.isNotBlank() && !it.trim().equals(title.trim(), true) }.orEmpty(),
                position = number(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS),
                duration = number(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS),
                // Some apps write seconds.
                engaged = if (engaged in 1 until 10_000_000_000L) engaged * 1000 else engaged,
                intentUri = text(TvContract.WatchNextPrograms.COLUMN_INTENT_URI),
                posterUri = text(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI)
                    .ifEmpty { text(TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI) },
            )
        }
    }
    result
} catch (e: Exception) {
    // Another app's provider: a broken one must not take the home screen down.
    Log.w("WatchNext", "Cannot read the watch next list", e)
    emptyList()
}

/** The link comes from another app: never let it grant access to our files. */
fun watchIntent(uri: String): Intent? = try {
    uri.takeIf { it.isNotEmpty() }?.let {
        Intent.parseUri(it, Intent.URI_INTENT_SCHEME).apply {
            flags = flags and (
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                ).inv() or Intent.FLAG_ACTIVITY_NEW_TASK
            selector = null
        }
    }
} catch (_: java.net.URISyntaxException) {
    null
}
