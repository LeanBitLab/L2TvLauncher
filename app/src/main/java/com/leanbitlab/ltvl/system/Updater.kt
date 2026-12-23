package com.leanbitlab.ltvl.system

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.leanbitlab.ltvl.media.openHttp
import com.leanbitlab.ltvl.media.readCapped
import org.json.JSONObject
import java.io.File

private const val LATEST = "https://api.github.com/repos/leanbitlab-org/L2TvLauncher/releases/latest"

private const val MAX_JSON = 1024 * 1024

class Release(val version: String, val apkUrl: String)

/** True if [latest] (a tag such as "v1.0.1") is a higher version than [current]. */
internal fun isNewer(latest: String, current: String): Boolean {
    fun parts(v: String) = v.trimStart('v', 'V').split('.', '-').map { it.toIntOrNull() ?: 0 }
    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val diff = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (diff != 0) return diff > 0
    }
    return false
}

/** The APK for this device's CPU, else the universal one. */
internal fun pickApk(names: List<String>, abis: Array<String>): String? =
    abis.firstNotNullOfOrNull { abi -> names.firstOrNull { Regex(Regex.escape(abi) + "(?![A-Za-z0-9_])") in it && it.endsWith(".apk") } }
        ?: names.firstOrNull { "universal" in it && it.endsWith(".apk") }

/** Blocks: run off the main thread. Null if the check failed. */
fun latestRelease(): Release? = runCatching {
    val conn = openHttp(LATEST) ?: return null
    val json = try { JSONObject(conn.readCapped(MAX_JSON) ?: return null) } finally { conn.disconnect() }
    val assets = json.getJSONArray("assets")
    val urls = (0 until assets.length()).associate { assets.getJSONObject(it).let { a -> a.getString("name") to a.getString("browser_download_url") } }
    val name = pickApk(urls.keys.toList(), Build.SUPPORTED_ABIS) ?: return null
    Release(json.getString("tag_name"), urls.getValue(name))
}.getOrNull()

/** Blocks. Downloads to the cache, reporting percent; a failed download leaves no file. */
fun download(context: Context, release: Release, onProgress: (Int) -> Unit): File? = runCatching {
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    val part = File(dir, "update.part")
    val conn = openHttp(release.apkUrl) ?: return null
    try {
        val total = conn.contentLength.toLong()
        part.outputStream().use { out ->
            conn.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                var done = 0L
                var last = -1
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    done += n
                    val percent = if (total > 0) (done * 100 / total).toInt() else 0
                    if (percent != last) onProgress(percent).also { last = percent }
                }
            }
        }
    } finally {
        conn.disconnect()
    }
    File(dir, "update.apk").also { check(part.renameTo(it)) }
}.getOrNull().also { if (it == null) File(context.cacheDir, "updates/update.part").delete() }

/** Hands the file to the system installer, which checks the signature matches the installed app. */
fun install(context: Context, apk: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
    context.startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}
