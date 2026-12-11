package com.leanbitlab.ltvl.system

import android.service.notification.NotificationListenerService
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

        /** Notifications the user can dismiss, with a readable title; empty when access is not granted. */
        fun active(): List<StatusBarNotification> = runCatching {
            instance?.activeNotifications?.filter { it.isClearable }.orEmpty()
        }.getOrDefault(emptyList())
    }
}
