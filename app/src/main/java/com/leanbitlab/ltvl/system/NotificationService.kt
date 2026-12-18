package com.leanbitlab.ltvl.system

import android.app.Notification
import android.service.notification.NotificationListenerService
import com.leanbitlab.ltvl.data.PrefsStore
import android.service.notification.StatusBarNotification

/** Gives the status bar bell its list. Android lets the user grant this in Notification access. */
class NotificationService : NotificationListenerService() {
    override fun onListenerConnected() { instance = this; changed() }
    override fun onListenerDisconnected() { if (instance === this) instance = null; changed() }
    override fun onNotificationPosted(sbn: StatusBarNotification) { changed() }
    override fun onNotificationRemoved(sbn: StatusBarNotification) { changed() }

    private fun changed() { onChange?.invoke() }

    companion object {
        @Volatile var instance: NotificationService? = null
        @Volatile var onChange: (() -> Unit)? = null

        /** Notifications to list, minus blocked apps and (if set) persistent ones; empty when access is not granted. */
        fun active(prefs: PrefsStore): List<StatusBarNotification> = runCatching {
            val blocked = prefs.blockedNotificationPackages
            instance?.activeNotifications?.filter {
                it.packageName !in blocked && (it.isClearable || !prefs.hidePersistentNotifications) &&
                    // Group summaries repeat their children, and media players are not alerts.
                    it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
                    it.notification.category != Notification.CATEGORY_TRANSPORT
            }.orEmpty()
        }.getOrDefault(emptyList())
    }
}
