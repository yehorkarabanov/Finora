package com.yehor.finora.domain.split

import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class ShareRuleTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val share = Money(4_500, pln)
    private val total = Money(18_000, pln)

    @Test
    fun storedFormRoundTrips() {
        val rules = mapOf(
            ShareRule.Equal to "EQUAL",
            ShareRule.Fraction(2) to "1/2",
            ShareRule.Fraction(3) to "1/3",
            ShareRule.Fraction(4) to "1/4",
            ShareRule.percent("12.50") to "12.5%",
            ShareRule.percent("100") to "100%",
            ShareRule.Exact("45".toBigDecimal().stripTrailingZeros(), total) to "EXACT",
        )
        rules.forEach { (rule, stored) ->
            assertEquals(stored, rule.store())
            assertEquals(rule, shareRuleOf(stored, share, total))
        }
    }

    @Test
    fun unknownTextIsTheSavedAmount() {
        listOf("???", "", "1/7", "-5%", "abc%", "%", "1e3%").forEach {
            assertEquals(it, ShareRule.exact(share, total), shareRuleOf(it, share, total))
        }
    }

    @Test
    fun trailingZerosDoNotMakeAnotherRule() {
        assertEquals(ShareRule.exact("80", total), ShareRule.exact("80.00", total))
        assertEquals(ShareRule.percent("25"), ShareRule.percent("25.0"))
    }
}
