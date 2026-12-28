package com.yehor.finora.data.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import com.yehor.finora.MainActivity
import com.yehor.finora.R
import com.yehor.finora.data.settings.LocaleResolution
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.amountSymbols
import com.yehor.finora.domain.operation.TransactionKind
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.DecimalFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject

/**
 * "Biedronka · 45.20 zł. Add this expense?" Only the latest payment is shown: Android folds several into a group, and a
 * tap on a group opens none of them. The others wait on Home, and so do all without the permission to notify.
 */
class PaymentNotifier @Inject constructor(@ApplicationContext private val base: Context) {

    private val manager = base.getSystemService(NotificationManager::class.java)

    fun show(payment: PaymentSuggestion) {
        if (base.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val context = LocaleResolution.wrap(base) // The language chosen in the app, not the phone's.
        // Silent: the wallet has just made its own sound. Still on top of the screen, so it can be answered at once.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.payments_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        val add = open(payment.id)
        val question = if (payment.kind == TransactionKind.INCOME) R.string.payments_ask_income else R.string.payments_ask_expense
        val hidden = builder(context, add).setContentTitle(context.getString(R.string.payments_hidden)).build()
        manager.activeNotifications.filter { it.id == NOTIFICATION }.forEach { manager.cancel(it.tag, it.id) }
        manager.notify(
            payment.id, NOTIFICATION,
            builder(context, add)
                .setContentTitle("${payment.shop} · ${format(payment.amount, context.resources.configuration.locales[0])}")
                .setContentText(context.getString(question))
                .setWhen(payment.paidAt)
                .setShowWhen(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                // On a locked phone that hides private content: neither the shop nor the amount.
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(hidden)
                .addAction(action(context, R.string.payments_add, add))
                .addAction(action(context, R.string.payments_skip, skip(payment.id)))
                .build(),
        )
    }

    fun cancel(id: String) = manager.cancel(id, NOTIFICATION)

    private fun builder(context: Context, open: PendingIntent) = Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentIntent(open)
        .setAutoCancel(true)

    private fun action(context: Context, label: Int, intent: PendingIntent) =
        Notification.Action.Builder(null as Icon?, context.getString(label), intent).build()

    private fun open(id: String): PendingIntent = PendingIntent.getActivity(
        base, 0,
        Intent(base, MainActivity::class.java)
            .setData(uri(id)) // Makes the intents of two payments different ones.
            .putExtra(EXTRA_SUGGESTION, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        FLAGS,
    )

    private fun skip(id: String): PendingIntent = PendingIntent.getBroadcast(
        base, 0, Intent(base, PaymentSkipReceiver::class.java).setData(uri(id)).putExtra(EXTRA_SUGGESTION, id), FLAGS,
    )

    private fun uri(id: String) = Uri.fromParts("payment", id, null)

    private fun format(money: Money, locale: Locale): String {
        val number = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = money.currency.scale
            maximumFractionDigits = money.currency.scale
            if (this is DecimalFormat) decimalFormatSymbols = amountSymbols(locale)
        }
        return "${number.format(money.toPlainString().toBigDecimal())} ${money.currency.symbol}"
    }

    companion object {
        /** The payment a notification was about, in the intent that opens [MainActivity]. */
        const val EXTRA_SUGGESTION = "payment_suggestion"

        private const val CHANNEL = "payment_suggestions"

        /** One number for all; the tag tells them apart. */
        private const val NOTIFICATION = 1
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}

/** "Don't add" in the notification: decided without opening the app. */
@AndroidEntryPoint
class PaymentSkipReceiver : BroadcastReceiver() {

    @Inject lateinit var inbox: PaymentInbox
    @Inject lateinit var notifier: PaymentNotifier

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(PaymentNotifier.EXTRA_SUGGESTION) ?: return
        notifier.cancel(id)
        val pending = goAsync()
        scope.launch {
            try {
                inbox.setDecided(id)
            } finally {
                pending.finish()
            }
        }
    }
}
