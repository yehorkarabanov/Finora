package com.yehor.finora.ui.split

import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.chart.withRest
import com.yehor.finora.domain.event.EventBalance
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ResolvedShare
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.ui.events.largest
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the line over a divided bill and the ones under the people of an event are made of. */
class PartsLineTest {
    private val usd = CurrencyRegistry.get("USD")
    private val eur = CurrencyRegistry.get("EUR")

    private fun share(id: Long, minor: Long, recorded: Money? = Money(minor, usd)) =
        ResolvedShare(id, ShareRule.Equal, Money(minor, usd), recorded, null, shareStale = false, recordedStale = false)

    private fun split(mine: Long, vararg people: ResolvedShare, excess: Long? = null) =
        ResolvedSplit(Money(24_000, usd), ShareRule.Equal, Money(mine, usd), false, people.toList(), excess?.let { Money(it, usd) })

    private fun parts(split: ResolvedSplit) = partsOf(split) { id -> if (id == null) Color.White else Color(id.toInt()) }

    @Test
    fun `three equal parts, me first`() {
        val parts = parts(split(8_000, share(1, 8_000), share(2, 8_000)))
        assertEquals(listOf(8_000.0, 8_000.0, 8_000.0), parts.map { it.weight })
        assertEquals(listOf(Color.White, Color(1), Color(2)), parts.map { it.color })
        assertEquals(3, parts.map { it.key }.toSet().size)
    }

    @Test
    fun `a share without a rate has no part, the others keep theirs`() =
        assertEquals(listOf(8_000.0, 8_000.0), parts(split(8_000, share(1, 8_000, recorded = null), share(2, 8_000))).map { it.weight })

    @Test
    fun `what has no owner in the line yet is a pale rest, so it never looks complete`() {
        val shown = parts(split(8_000, share(1, 8_000, recorded = null), share(2, 8_000)))
        val line = withRest(shown, 24_000.0, Color.Gray)
        assertEquals(listOf(8_000.0, 8_000.0, 8_000.0), line.map { it.weight })
        assertEquals(Color.Gray, line.last().color)
    }

    @Test
    fun `a bill divided whole has no rest`() {
        val shown = parts(split(8_000, share(1, 8_000), share(2, 8_000)))
        assertEquals(shown, withRest(shown, 24_000.0, Color.Gray))
        val excess = parts(split(0, share(1, 24_001), share(2, 12_000), excess = 12_001))
        assertEquals(excess, withRest(excess, 24_000.0, Color.Gray))
        assertEquals("nothing yet", emptyList<Any>(), withRest(emptyList(), 0.0, Color.Gray))
    }

    @Test
    fun `who gets nothing has no part`() =
        assertEquals(listOf(Color(2)), parts(split(0, share(1, 0), share(2, 24_000))).map { it.color })

    @Test
    fun `an excess stays inside the bill`() {
        val weights = parts(split(0, share(1, 24_000), share(2, 12_000), excess = 12_000)).map { it.weight }
        assertEquals(24_000.0, weights.sum(), 0.001)
        assertEquals("their proportion stays", 2.0, weights[0] / weights[1], 0.001)
    }

    @Test
    fun `the largest difference is taken per currency`() {
        val (anna, denis) = listOf("Anna", "Denis").mapIndexed { i, name -> EventPerson(i + 1L, name, 0, null) }
        val balances = listOf(
            EventBalance(null, usd, Money(20_000, usd), Money(3_800, usd)),
            EventBalance(anna, usd, Money(0, usd), Money(4_200, usd)),
            EventBalance(denis, eur, Money(2_400, eur), Money(0, eur)),
        )
        assertEquals(mapOf(usd to 16_200L, eur to 2_400L), balances.largest())
    }
}
