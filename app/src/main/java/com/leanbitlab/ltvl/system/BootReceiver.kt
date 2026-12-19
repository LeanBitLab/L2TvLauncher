package com.leanbitlab.ltvL // the Flutter app's name, as for the services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.leanbitlab.ltvl.data.PrefsStore
import com.leanbitlab.ltvl.ui.LauncherActivity

/**
 * Opens the launcher after boot when "Start on boot" is on, for TVs whose own launcher always wins.
 * Android 10+ only allows this while the Home fix is on or the app may draw over others.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED || !PrefsStore(context).startOnBoot) return
        context.startActivity(Intent(context, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
