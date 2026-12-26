package com.yehor.finora.domain.capture

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import java.math.BigDecimal

/** What the notifications of different apps have in common. */
object PaymentText {

    private val invisible = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]")
    private val spaces = Regex("[\\s\\u00A0\\u2007\\u202F]+")

    /** Without direction marks, and with ordinary single spaces. */
    fun clean(text: String): String = text.replace(invisible, "").replace(spaces, " ").trim()

    // Beginnings of words in the languages of the phones around: English, Polish, Russian, Ukrainian, German.
    private val refusal = listOf("declin", "fail", "reject", "odrzuc", "nieudan", "отклон", "не прош", "не удал", "відхил", "не вдал", "abgelehnt", "fehlgeschl")
    private val refund = listOf("refund", "zwrot", "возврат", "повернен", "erstatt")

    fun isRefusal(text: String): Boolean = text.hasAny(refusal)

    fun kind(text: String): TransactionKind = if (text.hasAny(refund)) TransactionKind.INCOME else TransactionKind.EXPENSE

    private fun String.hasAny(beginnings: List<String>) = lowercase().let { text -> beginnings.any { it in text } }

    // The word before the card's name, so the row says "Visa ••1234" and not "with Visa ••1234".
    private val beforeCard = Regex("^(?:with|to|karta|kartą|картой|карта|на карту|карткою|картка|mit|auf)\\s+", RegexOption.IGNORE_CASE)

    /** The card in what is left of a text, or null when nothing is. */
    fun card(rest: String): String? =
        rest.trim { it in " –—-,.:;|·" }.replace(beforeCard, "").trim().takeIf { text -> text.any(Char::isLetterOrDigit) }

    fun hasCardDigits(card: String): Boolean = lastFour.containsMatchIn(card)
}

private val lastFour = Regex("[•·*.]{2,}\\s?(\\d{4})(?!\\d)")

/** What two notifications about one card have in common: its last four digits, or else its whole name. */
fun cardKey(card: String?): String? = card?.let { lastFour.find(it)?.groupValues?.get(1) ?: it.lowercase() }

private val branchNumber = Regex("(^|\\s)\\d+(?=\\s|$)")

/** A shop without the number of its branch: "LIDL 2306" and "Lidl 1190" are one shop. */
fun shopKey(shop: String): String {
    val name = PaymentText.clean(shop).lowercase()
    return PaymentText.clean(name.replace(branchNumber, " ")).ifEmpty { name }
}

class FoundMoney(val money: Money, val range: IntRange)

/**
 * Finds amounts in a text of any language: a number right beside a currency code or sign. [accountCurrencies] decide
 * what an ambiguous sign means, e.g. `$` for someone with an account in Australian dollars.
 */
class MoneyReader(private val accountCurrencies: Set<Currency>) {

    /** The first amount in [text], or null. */
    fun find(text: String): FoundMoney? = pattern.findAll(text).firstNotNullOfOrNull { match ->
        val (before, numberBefore, numberAfter, after) = match.destructured
        val currency = currencyOf(before.ifEmpty { after })
        amount(numberBefore.ifEmpty { numberAfter }, currency)?.let { FoundMoney(it, match.range) }
    }

    private fun currencyOf(sign: String): Currency {
        val candidates = signs.getValue(sign.lowercase())
        // The first candidate is the usual meaning.
        return candidates.first().takeIf { it in accountCurrencies || candidates.size == 1 }
            ?: candidates.firstOrNull { it in accountCurrencies }
            ?: candidates.first()
    }

    private fun amount(number: String, currency: Currency): Money? {
        val digits = number.replace(" ", "").replace("'", "").replace("’", "")
        val last = digits.indexOfLast { it == ',' || it == '.' }
        val fraction = if (last < 0) "" else digits.substring(last + 1)
        val repeated = last >= 0 && digits.count { it == digits[last] } > 1
        // "1,399" is a thousand unless the currency has three decimals; "1.234.567" can't have a fraction at all.
        val grouped = last >= 0 && (repeated || (fraction.length == 3 && currency.scale != 3))
        val whole = (if (last < 0 || grouped) digits else digits.substring(0, last)).filter(Char::isDigit)
        val plain = if (last < 0 || grouped || fraction.isEmpty()) whole else "$whole.$fraction"
        return runCatching { Money.parse(BigDecimal(plain).toPlainString(), currency) }.getOrNull()
    }

    private companion object {
        /** Signs that the registry does not have, or that mean more than one currency. The usual meaning is first. */
        val extraSigns = mapOf(
            "$" to listOf("USD", "CAD", "AUD", "NZD", "SGD", "HKD", "MXN"),
            "¥" to listOf("JPY", "CNY"),
            "kr" to listOf("SEK", "NOK", "DKK"),
            "₽" to listOf("RUB"), "руб" to listOf("RUB"),
            "грн" to listOf("UAH"),
            "₺" to listOf("TRY"),
            "₪" to listOf("ILS"),
            "₸" to listOf("KZT"),
            "₾" to listOf("GEL"),
            "lei" to listOf("RON"),
            "fr." to listOf("CHF"),
        )

        val signs: Map<String, List<Currency>> = buildMap {
            CurrencyRegistry.all.forEach { currency ->
                put(currency.code.lowercase(), listOf(currency))
                putIfAbsent(currency.symbol.lowercase(), listOf(currency))
            }
            extraSigns.forEach { (sign, codes) -> put(sign, codes.mapNotNull(CurrencyRegistry::findOrNull)) }
        }

        val pattern: Regex = run {
            // Longer signs first, so "A$" is not read as "$".
            val sign = signs.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
            // Groups of three with a separator, or plain digits; then up to three decimals.
            val number = "\\d{1,3}(?:[ .,'’]\\d{3})+(?:[.,]\\d{1,3})?|\\d+(?:[.,]\\d{1,3})?"
            Regex(
                "(?<![\\p{L}\\p{N}])($sign) ?($number)(?![\\p{N}])|(?<![\\p{N}.,•*])($number) ?($sign)(?![\\p{L}])",
                RegexOption.IGNORE_CASE,
            )
        }
    }
}
