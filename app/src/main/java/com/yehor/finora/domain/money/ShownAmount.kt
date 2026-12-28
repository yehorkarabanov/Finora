package com.yehor.finora.domain.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Between the thousands of every amount the app shows, in every language; a line never breaks there. */
private const val THOUSANDS_SPACE = '\u00A0'

/** Which signs an amount is shown with. */
enum class AmountSigns(internal val plus: String, internal val minus: String) {
    /** Only the minus: a balance. */
    Minus("", "-"),

    /** "+" and "-": an entry, a change. */
    Both("+", "-"),

    /** "+" and the long "−": a figure of the statistics. */
    LongMinus("+", "−"),
}

enum class AmountDecimals {
    All,

    /** None when they are all zeros. */
    IfAny,

    /** Rounded to whole units. */
    None,
}

/**
 * The one way an amount becomes a text to be shown: "≈ +1 234 567.50 zł". [converted] puts the "≈", [symbol] the currency
 * after it. Only what is being typed is written by the keypad, with [amountSymbols].
 */
fun shownAmount(
    minor: Long,
    currency: Currency,
    signs: AmountSigns = AmountSigns.Minus,
    decimals: AmountDecimals = AmountDecimals.All,
    converted: Boolean = false,
    symbol: Boolean = true,
): String {
    val exact = BigDecimal.valueOf(minor, currency.scale)
    val value = when {
        decimals == AmountDecimals.None -> exact.setScale(0, RoundingMode.HALF_UP)
        decimals == AmountDecimals.IfAny && exact.remainder(BigDecimal.ONE).signum() == 0 -> exact.setScale(0)
        else -> exact
    }
    return buildString {
        if (converted) append("≈ ")
        if (value.signum() != 0) append(if (value.signum() > 0) signs.plus else signs.minus)
        append(value.abs().toPlainString().withThousands())
        if (symbol) append(' ').append(currency.symbol)
    }
}

private val ThousandsBreak = Regex("""(?<=\d)(?=(\d{3})+(?!\d))""")

/** "1234567.50" as "1 234 567.50". For a number that is no money yet; money goes through [shownAmount]. */
fun String.withThousands(): String {
    val whole = substringBefore('.')
    return whole.replace(ThousandsBreak, THOUSANDS_SPACE.toString()) + substring(whole.length)
}

/** The signs of an amount that is typed: the decimal separator of the language, and the app's space between the thousands. */
fun amountSymbols(locale: Locale = Locale.getDefault(Locale.Category.FORMAT)): DecimalFormatSymbols =
    DecimalFormatSymbols.getInstance(locale).apply { groupingSeparator = THOUSANDS_SPACE }
