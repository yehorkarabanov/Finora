package com.yehor.finora.domain.capture

/**
 * Google Wallet after a payment by phone. The title is the shop; the text has the amount and the card in the phone's
 * language: `Kwota 136,39 zł – karta Revolut Wspólny`, `HUF804.00 with Revolut Mastercard ••1413`. So only the amount
 * and its currency are looked for, and the card is what is left.
 */
object GoogleWalletSource : PaymentSource {

    override val id = "google_wallet"
    override val packages = setOf("com.google.android.apps.walletnfcrel")

    override fun parse(title: String, text: String, money: MoneyReader): ReportedPayment? {
        val shop = PaymentText.clean(title)
        val body = PaymentText.clean(text)
        val found = money.find(body) ?: return null
        if (shop.isEmpty() || found.money.amountMinor == 0L || PaymentText.isRefusal("$shop $body")) return null
        // The card is named after the amount. Words before it ("Kwota") are not a card, unless they have its digits.
        val card = PaymentText.card(body.substring(found.range.last + 1))
            ?: PaymentText.card(body.substring(0, found.range.first))?.takeIf(PaymentText::hasCardDigits)
        return ReportedPayment(found.money, shop, card, PaymentText.kind(body))
    }
}
