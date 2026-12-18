package com.leanbitlab.ltvl.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.LtvDbHelper

/**
 * The database is the source for the first frame; [refresh] then brings it in line with the system.
 * All calls except [watch] block: run them off the main thread.
 */
class AppRepository(private val context: Context, private val db: LtvDbHelper, private val onRemoved: (String) -> Unit = {}) {

    /** Returns true if anything changed. */
    fun refresh(): Boolean {
        val installed = installedApps()
        // An empty answer means PackageManager failed: deleting everything would lose the layout.
        if (installed.isEmpty()) return false
        val (changed, missing) = diff(db.apps(), installed)
        // A partial list right after boot also omits apps that are still installed: delete only what PackageManager does not know.
        val removed = missing.filter { !isInstalled(it) }
        if (changed.isNotEmpty()) db.upsertApps(changed)
        if (removed.isNotEmpty()) {
            db.deleteApps(removed)
            removed.forEach(onRemoved) // a reinstall with the same version code must not show the old icon
        }
        return changed.isNotEmpty() || removed.isNotEmpty()
    }

    /** Calls [onChange] on the main thread after a package changes. Pass the result to [unwatch] when done. */
    fun watch(onChange: () -> Unit): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                // The removal half of an update: PACKAGE_REPLACED follows.
                if (intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                    intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                ) return
                onChange()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        return receiver
    }

    /** Must go through the context that registered the receiver. */
    fun unwatch(receiver: BroadcastReceiver) = context.unregisterReceiver(receiver)

    private fun isInstalled(name: String) = try {
        context.packageManager.getPackageInfo(name, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    private fun installedApps(): List<AppEntry> {
        val pm = context.packageManager
        fun packages(category: String) = pm
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)
            .associateBy { it.activityInfo.packageName }
        val tv = packages(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val all = packages(Intent.CATEGORY_LAUNCHER) + tv
        return (all - context.packageName).mapNotNull { (name, info) ->
            val version = try {
                PackageInfoCompat.getLongVersionCode(pm.getPackageInfo(name, 0))
            } catch (_: PackageManager.NameNotFoundException) {
                return@mapNotNull null // uninstalled since the query
            }
            AppEntry(
                packageName = name,
                displayName = info.activityInfo.applicationInfo.loadLabel(pm).toString(),
                versionCode = version,
                isSideloaded = name !in tv,
                isHidden = false,
                lastLaunched = 0,
            )
        }
    }
}

/** Apps to insert or update, and packages to delete. User state in [stored] does not count as a change. */
internal fun diff(stored: List<AppEntry>, installed: List<AppEntry>): Pair<List<AppEntry>, List<String>> {
    val old = stored.associateBy { it.packageName }
    val changed = installed.filter {
        val before = old[it.packageName]
        before == null || before.copy(isHidden = it.isHidden, lastLaunched = it.lastLaunched) != it
    }
    val present = installed.mapTo(HashSet()) { it.packageName }
    return changed to old.keys.filterNot { it in present }
}
