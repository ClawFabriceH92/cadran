package com.trucdecomptable.cadran

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.trucdecomptable.cadran.util.Diag

/**
 * Reçoit les notifications postées par les autres applications et réveille
 * l'écran (luminosité + bannière dans la page). Les notifications permanentes
 * (musique, progression, résumé de groupe) sont ignorées pour ne pas laisser
 * l'écran allumé en permanence.
 */
class NotificationSvc : NotificationListenerService() {

    override fun onListenerConnected() {
        Diag.record("notif", "service d'écoute connecté")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        if (sbn.packageName == packageName) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (n.category == Notification.CATEGORY_PROGRESS) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        Diag.record("notif", "notification de ${sbn.packageName}")
        MainActivity.notificationHandler?.invoke(title, text)
    }
}
