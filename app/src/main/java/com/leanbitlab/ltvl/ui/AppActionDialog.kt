package com.leanbitlab.ltvl.ui

import android.graphics.drawable.Drawable
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.data.CategoryKind
import com.leanbitlab.ltvl.data.SortMode
import com.leanbitlab.ltvl.data.contains
import com.leanbitlab.ltvl.data.homeRows
import com.leanbitlab.ltvl.data.toggleFavorite
import com.leanbitlab.ltvl.data.toggleMember
import com.leanbitlab.ltvl.data.updateApp

/** A page of choices in the settings drawer, so every popup looks like the settings. */
fun menu(
    activity: LauncherActivity, title: CharSequence, entries: List<Pair<CharSequence, () -> Unit>>,
    message: CharSequence? = null, icons: List<Drawable?>? = null,
) = activity.showMenu(title, entries, message, icons)

fun showAppActions(activity: LauncherActivity, app: AppEntry, category: Category) {
    val layout = activity.layout
    val name = app.packageName
    val favorite = layout.categories.any { it.kind == CategoryKind.FAVORITES && layout.contains(it.id, name) }
    val entries = mutableListOf<Pair<CharSequence, () -> Unit>>()
    fun add(label: Int, action: () -> Unit) = entries.add(activity.getString(label) to action)

    add(R.string.open) { activity.open(app) }
    add(if (favorite) R.string.unfavorite else R.string.favorite) { activity.edit { it.toggleFavorite(name) } }
    if (layout.categories.any { it.kind != CategoryKind.LAST_USED }) {
        add(R.string.add_to_category) {
            menu(activity, activity.getString(R.string.add_to_category), activity.layout.categories
                .filter { it.kind != CategoryKind.LAST_USED }
                .map { target ->
                    val mark = if (activity.layout.contains(target.id, name)) "✓ " else ""
                    (mark + target.name) to { activity.edit { it.toggleMember(target.id, name) } }
                })
        }
    }
    if (category.sortMode == SortMode.MANUAL && category.kind != CategoryKind.LAST_USED) {
        add(R.string.move) { activity.startMoving(category.id, name) }
    }
    if (category.id >= 0 && layout.homeRows().size > 1) { // -1: "All apps", always last
        add(R.string.move_category) { activity.startMoving(category.id, name, wholeCategory = true) }
    }
    add(R.string.set_banner) { activity.pickBanner(name) }
    if (activity.hasCustomBanner(name)) add(R.string.clear_banner) { activity.clearBanner(name) }
    add(R.string.hide) { activity.edit { data -> data.updateApp(name) { it.copy(isHidden = true) } } }
    add(R.string.app_info) {
        activity.tryStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", name, null)))
    }
    add(R.string.uninstall) { activity.uninstall(name) }
    menu(activity, app.displayName, entries)
}
