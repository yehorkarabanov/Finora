package com.yehor.finora.data.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.domain.capture.PaymentSources
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android hands over the notifications of every app; all but those of [PaymentSources] are dropped by package name,
 * before their text is read. Nothing is logged or sent anywhere.
 */
@AndroidEntryPoint
class PaymentNotificationListener : NotificationListenerService() {

    @Inject lateinit var settings: PaymentCaptureSettings
    @Inject lateinit var capture: PaymentCapture

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    /** Payments made while Android had the listener off, e.g. after a restart; known ones are recognized. */
    override fun onListenerConnected() {
        if (!settings.enabled.value) return
        runCatching { activeNotifications }.getOrNull()?.forEach(::onNotificationPosted)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val source = PaymentSources.of(sbn.packageName) ?: return
        if (!settings.enabled.value) return
        val notification = sbn.notification
        if (notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = (notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
            ?: notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString() ?: return
        // `when` stays the same when the app updates its notification; it can be missing or in the future.
        val paidAt = notification.`when`.takeIf { it in 1..sbn.postTime } ?: sbn.postTime
        scope.launch { capture.onNotification(source, title, text, paidAt) }
    }
}
