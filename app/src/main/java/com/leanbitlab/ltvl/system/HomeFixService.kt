// Class names kept from the Flutter app (the application id is new, so they could be renamed).

package com.leanbitlab.ltvL

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import android.view.accessibility.AccessibilityEvent
import com.leanbitlab.ltvl.ui.LauncherActivity

/** For TVs whose own launcher takes the Home button: catches it and opens this one. */
class LauncherAccessibilityService : AccessibilityService() {
    private var dreaming = false
    private val dreamReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            dreaming = intent.action == Intent.ACTION_DREAMING_STARTED
        }
    }

    private var registered = false

    override fun onServiceConnected() {
        registered = true
        ContextCompat.registerReceiver(this, dreamReceiver, IntentFilter(Intent.ACTION_DREAMING_STARTED).apply { addAction(Intent.ACTION_DREAMING_STOPPED) }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (registered) unregisterReceiver(dreamReceiver)
        registered = false
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return super.onKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            // A consumed Home never wakes the screensaver, which would stay on top of us.
            if (dreaming) performGlobalAction(GLOBAL_ACTION_BACK)
            startActivity(
                Intent(this, LauncherActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
        return true
    }
}
