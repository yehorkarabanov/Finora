package com.yehor.finora.domain.capture

import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The texts marked "real" were recorded from phones by other open-source apps; see the spec (#122). */
class GoogleWalletSourceTest {

    private fun parse(title: String, text: String, vararg accountCurrencies: String = arrayOf("PLN")) =
        GoogleWalletSource.parse(title, text, MoneyReader(accountCurrencies.map(CurrencyRegistry::get).toSet()))

    private fun money(minor: Long, code: String) = Money(minor, CurrencyRegistry.get(code))

    @Test
    fun `real, Polish`() {
        val payment = parse("LIDL 2306", "Kwota 136,39 zł – karta Revolut Wspólny")!!
        assertEquals(money(13_639, "PLN"), payment.amount)
        assertEquals("LIDL 2306", payment.shop)
        assertEquals("Revolut Wspólny", payment.card)
        assertEquals(TransactionKind.EXPENSE, payment.kind)
    }

    @Test
    fun `real, English with the currency code first`() {
        val payment = parse("75. SZ. ABC ÁRUHÁZ", "HUF804.00 with Revolut Mastercard ••1413")!!
        assertEquals(money(80_400, "HUF"), payment.amount)
        assertEquals("75. SZ. ABC ÁRUHÁZ", payment.shop)
        assertEquals("Revolut Mastercard ••1413", payment.card)
    }

    @Test
    fun `real, a thousands separator is not a decimal point`() {
        assertEquals(money(139_900, "PKR"), parse("KFC", "PKR 1,399 with Meezan Bank")!!.amount)
        assertEquals(money(123_450, "ILS"), parse("Shop", "₪1,234.50 with Visa ••1234")!!.amount)
    }

    @Test
    fun `a dollar is the dollar of the user's account`() {
        assertEquals(money(1_250, "USD"), parse("ALDI Midland", "$12.50 with Visa •• 1234")!!.amount)
        assertEquals(money(1_250, "AUD"), parse("ALDI Midland", "$12.50 with Visa •• 1234", "AUD", "PLN")!!.amount)
        // The user has both: the plain sign means the US one.
        assertEquals(money(1_250, "USD"), parse("ALDI Midland", "$12.50 with Visa •• 1234", "AUD", "USD")!!.amount)
        assertEquals(money(1_250, "AUD"), parse("ALDI Midland", "A$12.50 with Visa •• 1234")!!.amount)
    }

    @Test
    fun `any language works, the words are not used`() {
        assertEquals(money(4_520, "PLN"), parse("Biedronka", "45,20 zł картой Visa ••1234")!!.amount)
        assertEquals(money(25_050, "UAH"), parse("Сільпо", "250,50 ₴ карткою ПриватБанк ••1234")!!.amount)
        assertEquals(money(1_000, "EUR"), parse("Lidl", "10 € mit Visa ••1234")!!.amount)
    }

    @Test
    fun `invisible characters and special spaces do not matter`() {
        assertEquals(money(123_456, "PLN"), parse("\u200EIKEA", "Kwota 1\u00A0234,56\u00A0zł\u202F– karta Visa")!!.amount)
        assertEquals("IKEA", parse("\u200EIKEA", "Kwota 1\u00A0234,56\u00A0zł – karta Visa")!!.shop)
    }

    @Test
    fun `whole amounts and amounts without a card`() {
        val payment = parse("Zabka 123", "Kwota 12 zł")!!
        assertEquals(money(1_200, "PLN"), payment.amount)
        assertNull(payment.card)
    }

    @Test
    fun `the digits of the card are not the amount`() {
        assertEquals(money(500, "PLN"), parse("Kiosk", "Visa ••1234, 5,00 zł")!!.amount)
    }

    @Test
    fun `what is not a payment is ignored`() {
        assertNull(parse("Google Wallet", "Add your boarding pass"))
        assertNull(parse("Google Wallet", "Visa ••1234 is ready to use"))
        assertNull(parse("Lidl", "Kwota 0,00 zł – karta Visa"))
        assertNull(parse("", "Kwota 5,00 zł – karta Visa"))
    }

    @Test
    fun `a refused payment is not suggested`() {
        assertNull(parse("Lidl", "Payment declined: 12,00 zł with Visa ••1234"))
        assertNull(parse("Płatność odrzucona", "Kwota 12,00 zł – karta Visa"))
        assertNull(parse("Lidl", "Платёж отклонён: 12,00 zł"))
        assertNull(parse("Lidl", "Платіж відхилено: 12,00 zł"))
    }

    @Test
    fun `a refund is an income`() {
        assertEquals(TransactionKind.INCOME, parse("Zara", "Refund: 99,00 zł to Visa ••1234")!!.kind)
        assertEquals(TransactionKind.INCOME, parse("Zara", "Zwrot 99,00 zł – karta Visa")!!.kind)
        assertEquals(TransactionKind.INCOME, parse("Zara", "Возврат 99,00 zł")!!.kind)
    }

    @Test
    fun `the same card has the same key whatever was paid`() {
        val first = parse("Lidl", "Kwota 136,39 zł – karta Revolut Wspólny")!!
        val second = parse("Zabka", "Kwota 7 zł – karta Revolut Wspólny")!!
        assertEquals(cardKey(first.card), cardKey(second.card))
        // Four digits are enough: the name of the bank may be written differently.
        assertEquals(cardKey("Visa ••1234"), cardKey("Visa Debit •• 1234"))
        assertNull(cardKey(null))
    }

    @Test
    fun `the branches of a shop share a key`() {
        assertEquals(shopKey("LIDL 2306"), shopKey("Lidl 1190"))
        assertEquals(shopKey("JMP S.A. BIEDRONKA 591"), shopKey("JMP S.A. BIEDRONKA 5158"))
        assertEquals("all digits still have a key", "7 11", shopKey("7 11"))
    }

    @Test
    fun `only the wallet's package is a source`() {
        assertEquals(GoogleWalletSource, PaymentSources.of("com.google.android.apps.walletnfcrel"))
        assertNull(PaymentSources.of("com.whatsapp"))
    }

    @Test
    fun `source ids and packages are unique`() {
        val sources = PaymentSources.all
        assertEquals(sources.size, sources.map { it.id }.toSet().size)
        assertEquals(sources.sumOf { it.packages.size }, sources.flatMap { it.packages }.toSet().size)
    }
}
