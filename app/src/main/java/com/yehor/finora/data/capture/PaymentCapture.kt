package com.yehor.finora.data.capture

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.security.AppLockRepository
import com.yehor.finora.domain.capture.MoneyReader
import com.yehor.finora.domain.capture.PaymentSource
import com.yehor.finora.domain.capture.PaymentSuggestion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** The switch in Settings. Of this phone, like the notification access it needs: no backup has it. */
@Singleton
class PaymentCaptureSettings @Inject constructor(@ApplicationContext private val context: Context) {

    private val prefs = context.getSharedPreferences("payment_capture", Context.MODE_PRIVATE)
    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun setEnabled(value: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, value) }
        _enabled.value = value
    }

    /** Whether the user let Finora read notifications in the phone's settings. */
    fun hasAccess(): Boolean =
        context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener(context))

    companion object {
        private const val KEY_ENABLED = "enabled"

        fun listener(context: Context) = ComponentName(context, PaymentNotificationListener::class.java)
    }
}

/** Whether the user is looking at the app, and not at its lock. */
@Singleton
class AppScreen @Inject constructor(private val lock: AppLockRepository) {
    @Volatile
    var started = false

    val open: Boolean get() = started && !lock.locked.value
}

/** From the text of a notification to a suggestion the user sees. */
@Singleton
class PaymentCapture @Inject constructor(
    private val inbox: PaymentInbox,
    private val accounts: AccountRepository,
    private val notifier: PaymentNotifier,
    private val screen: AppScreen,
) {
    suspend fun onNotification(source: PaymentSource, title: String, text: String, paidAt: Long) {
        val currencies = accounts.getAccounts().map { it.currency }.toSet()
        // A text no one has seen before must not crash the app: Android would hand it over again and again.
        val payment = runCatching { source.parse(title, text, MoneyReader(currencies)) }.getOrNull() ?: return
        val suggestion = PaymentSuggestion(
            id = UUID.randomUUID().toString(),
            sourceId = source.id,
            amount = payment.amount,
            shop = payment.shop,
            card = payment.card,
            kind = payment.kind,
            paidAt = paidAt,
        )
        // With the app open, its own popup asks; a notification on top would ask twice.
        if (inbox.add(suggestion) && !screen.open) notifier.show(suggestion)
    }
}
