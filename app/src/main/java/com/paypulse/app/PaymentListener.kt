package com.paypulse.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.*

/** Reads notifications only after the user grants Notification Access in system settings. */
class PaymentListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seen = HashMap<String, Int>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (text.isBlank()) return
        val h = (title + text).hashCode()
        if (seen[sbn.key] == h) return
        if (seen.size > 200) seen.clear()
        seen[sbn.key] = h
        val p = Parser.parse(sbn.packageName, title, text, sbn.postTime) ?: return
        scope.launch {
            Repo.add(applicationContext, p)
            Summary.refresh(applicationContext)
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
