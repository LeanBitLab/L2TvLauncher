package com.leanbitlab.ltvl.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import com.leanbitlab.ltvl.system.WeatherReceiver
import android.widget.Toast
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.BackupManager
import com.leanbitlab.ltvl.media.replaceFile
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Saving and restoring a backup from the home screen.

private fun LauncherActivity.backup() = BackupManager(this, app.db)

fun LauncherActivity.export(uri: Uri) = export({ Toast.makeText(this, R.string.export_done, Toast.LENGTH_LONG).show() }) {
    (contentResolver.openOutputStream(uri) ?: throw java.io.IOException("Cannot write"))
        .use { backup().export(it) }
}

/** Saves into the app's own folder, which Android deletes with the app: says so. Leaves no cut-off [file] behind when the storage is full. */
fun LauncherActivity.export(file: File) = export({
    menu(this, getString(R.string.export_done), listOf(getString(android.R.string.ok) to {}), "${file.path}\n\n${getString(R.string.export_in_app_folder)}")
}) {
    replaceFile(file, backupDir()) { part -> part.outputStream().use { backup().export(it) } }
}

private fun LauncherActivity.export(done: () -> Unit, write: () -> Unit) {
    scope.launch {
        val result = withContext(app.dbDispatcher) { runCatching(write) }
        if (result.isSuccess) done() else Toast.makeText(this@export, R.string.export_failed, Toast.LENGTH_LONG).show()
    }
}

fun LauncherActivity.backupDir(): File = getExternalFilesDir(null) ?: filesDir

fun LauncherActivity.pickBackup() {
    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
    try {
        @Suppress("DEPRECATION")
        startActivityForResult(pick, REQUEST_RESTORE)
    } catch (_: ActivityNotFoundException) {
        // Many TVs have no file picker: offer the files in the app's own folder.
        val files = backupDir().listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedByDescending { it.name }
        if (files.isEmpty()) {
            Toast.makeText(this, getString(R.string.no_backups, backupDir().path), Toast.LENGTH_LONG).show()
        } else {
            val entries = files.map { file -> file.name to { confirmRestore { file.inputStream() } } }
            val open = drawer?.takeIf { it.isOpen }
            if (open != null) open.pick(getString(R.string.restore_backup), entries) else menu(this, getString(R.string.restore_backup), entries)
        }
    }
}

fun LauncherActivity.confirmRestore(open: () -> java.io.InputStream) = menu(this, getString(R.string.restore_backup),
    listOf(getString(R.string.restore_backup) to { restore(open) }, getString(android.R.string.cancel) to {}),
    getString(R.string.restore_confirm))

private fun LauncherActivity.restore(open: () -> java.io.InputStream) {
    scope.launch {
        val result = withContext(app.dbDispatcher) {
            runCatching { open().use { backup().import(it) } }
        }
        val message = if (result.isSuccess) R.string.restore_done else R.string.restore_failed
        Toast.makeText(this@restore, message, Toast.LENGTH_LONG).show()
        if (result.isSuccess) {
            app.prefs.defaultsCreated = true
            app.askBackdrop = true
            if (app.prefs.place != null) WeatherReceiver.clear(this@restore)
            recreate() // applies the language and Continue Watching too; onCreate scans the apps
        }
    }
}
