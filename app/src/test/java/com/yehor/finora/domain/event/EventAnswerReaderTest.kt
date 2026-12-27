package com.yehor.finora.domain.event

import com.yehor.finora.domain.event.EventFixture.JPY
import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.auchan
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.event
import com.yehor.finora.domain.event.EventFixture.max
import com.yehor.finora.domain.event.EventFixture.mine
import com.yehor.finora.domain.event.EventFixture.people
import com.yehor.finora.domain.event.EventFixture.pizza
import com.yehor.finora.domain.event.EventFixture.pln
import com.yehor.finora.domain.event.EventFixture.rates
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventAnswerReaderTest {
    private val names = EventNames(people, "Me")
    private val event = event()
    private val reader = EventAnswerReader(event, names)

    private fun answer(vararg purchases: String, code: String = "k7m2") = """{"event":"$code","purchases":[${purchases.joinToString()}]}"""

    private fun read(text: String) = reader.read(text) as EventAnswer.Read

    private fun parts(id: Any, vararg parts: String) = """{"id":$id,"parts":[${parts.joinToString()}]}"""
    private fun part(amount: String, people: String) = """{"what":"x","amount":$amount,"for":{$people}}"""

    private val all = """"Me":1,"Vadym":1,"Anna":1,"Denys":1,"Max":1"""

    /** The shares by name, in minor units, as the split page would show them. */
    private fun shares(text: String, event: Event = this.event): Map<String, Long> {
        val reader = EventAnswerReader(event, EventNames(event.people, "Me"))
        val answer = reader.read(text) as EventAnswer.Read
        assertEquals(emptyList<AnswerProblem>(), answer.problems)
        val planned = EventSplitPlanner(event.people, rates).plan(answer.purchases.map { it.purchase }, reader.splits(answer)).purchases.single()
        val split = planned.split ?: return emptyMap()
        val payer = (planned.purchase.payer?.name ?: "Me") to split.mine.amountMinor
        return (listOf(payer) + split.sharing.map { share -> (people.find { EventParty.idOf(it) == share.accountId }?.name ?: "Me") to share.share.amountMinor }).toMap()
    }

    @Test
    fun `the answer of the spec`() {
        val text = answer(parts(1, part("\"120.00\"", """"Me":1,"Vadym":2"""), part("\"rest\"", all)))
        // Drinks 40 and 80, food 36 each.
        assertEquals(mapOf("Me" to 7_600L, "Vadym" to 11_600L, "Anna" to 3_600L, "Denys" to 3_600L, "Max" to 3_600L), shares(text))
        assertTrue(reader.splits(read(text)).getValue(1)!!.people.all { it.rule is ShareRule.Exact })
    }

    @Test
    fun `text around the answer is ignored and the last answer counts`() {
        val first = answer(parts(2, part("\"rest\"", all)))
        val last = answer(parts(2, part("\"rest\"", """"Me":1,"Anna":1""")))
        val text = "Sure {smile}! Here it is:\n```json\n$first\n```\nOr, without Denys:\n```json\n$last\n```\nAnything else? {}"
        assertEquals(mapOf("Vadym" to 0L, "Me" to 6_000L, "Anna" to 6_000L), shares(text))
    }

    @Test
    fun `equal weights stay equal`() {
        val draft = SplitDraft(ShareRule.Equal, (listOf(EventParty.ME) + listOf(anna, denys, max).map { EventParty.idOf(it) }).map { SplitPerson(it) })
        assertEquals(draft, reader.splits(read(answer(parts(2, part("\"rest\"", all))))).getValue(2))
        assertEquals(draft, reader.splits(read(answer(parts(2, part("120", all.replace(":1", ":2.5")))))).getValue(2))
        assertEquals(draft, reader.splits(read(answer(parts(2, part("20", all), part("\"rest\"", all))))).getValue(2))
    }

    @Test
    fun `only the payer had it`() {
        assertNull(reader.splits(read(answer(parts(2, part("\"rest\"", """"Vadym":1"""))))).getValue(2))
    }

    @Test
    fun `thirds of several parts add up, the rest goes to the payer`() {
        val hundred = event(listOf(mine(1, pln(10_000))))
        val text = answer(parts(1, part("\"50\"", """"Me":1,"Anna":1,"Max":1"""), part("\"50\"", """"Me":1,"Anna":1,"Max":1,"Vadym":0""")))
        assertEquals(mapOf("Me" to 3_334L, "Anna" to 3_333L, "Max" to 3_333L), shares(text, hundred))
        val uneven = answer(parts(1, part("\"50\"", """"Anna":1,"Max":2"""), part("\"50\"", """"Anna":1,"Max":1,"Denys":1""")))
        assertEquals(10_000L, shares(uneven, hundred).values.sum())
        assertEquals(mapOf("Me" to 0L, "Anna" to 3_334L, "Denys" to 1_666L, "Max" to 5_000L), shares(uneven, hundred))
    }

    @Test
    fun `numbers are read or refused, never guessed`() {
        fun ok(amount: String) = read(answer(parts(2, part(amount, all)))).problems.isEmpty()
        listOf("120", "120.0", "\"120\"", "\"120,00\"", "\"120.00 PLN\"", "\"120 zł\"").forEach { assertTrue(it, ok(it)) }
        listOf("\"1,000\"", "\"120.000\"", "1.2e2", "-120", "\"120 EUR\"", "\"all\"", "null", "true", "0").forEach { assertFalse(it, ok(it)) }
        val yen = event(listOf(mine(1, Money(5_000, JPY))))
        assertEquals(mapOf("Me" to 2_500L, "Anna" to 2_500L), shares(answer(parts(1, part("\"5000.00\"", """"Me":1,"Anna":1"""))), yen))
    }

    @Test
    fun `a wrong purchase is named and the others can be used`() {
        val read = read(
            answer(
                parts(1, part("\"100\"", all), part("\"150\"", all)),
                parts("\"#2\"", part("\"rest\"", all)),
                parts(77, part("\"rest\"", all)),
            ),
        )
        assertEquals(listOf(pizza), read.purchases.map { it.purchase })
        assertEquals(
            listOf(
                AnswerProblem(auchan, AnswerReason.WrongSum(pln(-5_000))),
                AnswerProblem(null, AnswerReason.NoSuchPurchase("77")),
            ),
            read.problems,
        )
        val tooMuch = read(answer(parts(1, part("\"400\"", all), part("\"rest\"", all))))
        assertEquals(listOf(AnswerProblem(auchan, AnswerReason.WrongSum(pln(10_000)))), tooMuch.problems)
    }

    @Test
    fun `broken purchases`() {
        fun reasons(vararg purchases: String) = read(answer(*purchases)).problems.map { it.reason }
        assertEquals(listOf(AnswerReason.Unreadable), reasons("""{"id":1}"""))
        assertEquals(listOf(AnswerReason.Unreadable), reasons(parts(1)))
        assertEquals(listOf(AnswerReason.Unreadable), reasons(parts(1, part("\"rest\"", ""))))
        assertEquals(listOf(AnswerReason.Unreadable), reasons(parts(1, part("\"rest\"", """"Me":0"""))))
        assertEquals(listOf(AnswerReason.Unreadable), reasons(parts(1, part("\"rest\"", """"Me":-1"""))))
        assertEquals(listOf(AnswerReason.Unreadable), reasons(parts(1, part("\"rest\"", all), part("\"rest\"", all))))
        assertEquals(listOf(AnswerReason.NoSuchPurchase("")), reasons("\"text\""))
        val repeated = read(answer(parts(1, part("\"rest\"", all)), parts(1, part("\"rest\"", all)), parts(1, part("\"rest\"", all))))
        assertEquals(listOf(AnswerProblem(auchan, AnswerReason.Repeated)), repeated.problems)
        assertEquals(emptyList<AnsweredPurchase>(), repeated.purchases)
    }

    @Test
    fun `not an answer`() {
        assertEquals(EventAnswer.Missing, reader.read(""))
        assertEquals(EventAnswer.Missing, reader.read("Who had the pizza?"))
        assertEquals(EventAnswer.Missing, reader.read("""{"event":"k7m2"}"""))
        assertEquals(EventAnswer.Missing, reader.read("{".repeat(10_000)))
        assertEquals(EventAnswer.OtherEvent, reader.read(answer(code = "zzzz")))
        assertEquals(EventAnswer.OtherEvent, reader.read("""{"purchases":[]}"""))
    }

    @Test
    fun `the prompt itself is not an answer`() {
        val parts = EventPrompt.parts(event.unsplit, event.people, names, { "$it paid" }, { "shared by $it" }, ZoneOffset.UTC)
        assertEquals("- Me\n- Vadym\n- Anna\n- Denys\n- Max", parts.people)
        assertEquals(
            "#1 · 300.00 PLN · Me paid · 1970-01-01 · Auchan: food, drinks\n#2 · 120.00 PLN · Vadym paid · 1970-01-01 · Pizza",
            parts.purchases,
        )
        assertEquals(EventAnswer.Prompt, reader.read("Rules: ${parts.people}\n${parts.example}\nThe code is k7m2"))
        // The example is a right answer once it has the code, so an AI that copies its form can't go wrong.
        val filled = read(parts.example.replace(EventPrompt.EXAMPLE_CODE, event.code))
        assertEquals(emptyList<AnswerProblem>(), filled.problems)
        assertEquals(emptyList<String>(), filled.unknownNames)
    }

    @Test
    fun `the prompt says who shares a purchase so far`() {
        val exact = SplitDraft(ShareRule.exact("200", pln(30_000)), listOf(SplitPerson(EventParty.idOf(anna), ShareRule.exact("100", pln(30_000)))))
        val planned = listOf(auchan.copy(plan = PurchasePlan(exact)), pizza.copy(plan = pizza.toggled(null, event.people)))
        val parts = EventPrompt.parts(planned, event.people, names, { "$it paid" }, { "shared by $it" }, ZoneOffset.UTC)
        val (first, second) = parts.purchases.lines()
        assertTrue(first, first.endsWith("Auchan: food, drinks · shared by Me 200.00, Anna 100.00"))
        assertTrue(second, second.endsWith("Pizza · shared by Vadym, Anna, Denys, Max"))
    }

    @Test
    fun `a broken correction doesn't bring the first answer back`() {
        val first = answer(parts(2, part("\"rest\"", all)))
        assertEquals(EventAnswer.Missing, reader.read("$first\nSorry, corrected:\n" + first.dropLast(4)))
        assertEquals(EventAnswer.Missing, reader.read("$first\n" + first.replace("\"parts\":", "\"parts\"")))
        // What is broken before the answer doesn't matter.
        assertEquals(1, read(first.dropLast(4) + "\n" + first).purchases.size)
        assertEquals(1, read("$first\nAnything else {smile}?").purchases.size)
    }

    @Test
    fun `an answer in typographic quotes under the prompt`() {
        val prompt = EventPrompt.parts(event.unsplit, event.people, names, { "$it paid" }, { "shared by $it" }, ZoneOffset.UTC).example
        val answer = answer(parts(2, part("\"rest\"", all))).replace('"', '”')
        assertEquals(1, read("$prompt\n$answer").purchases.size)
    }

    @Test
    fun `a thousand is not guessed in a currency with three decimals`() {
        val dinars = event(listOf(mine(1, Money(1_500_000, com.yehor.finora.domain.money.CurrencyRegistry.get("KWD")))))
        val reader = EventAnswerReader(dinars, names)
        fun ok(amount: String) = (reader.read(answer(parts(1, part("\"$amount\"", all), part("\"rest\"", all)))) as EventAnswer.Read).problems.isEmpty()
        assertFalse(ok("1,000"))
        assertTrue(ok("1.000"))
    }

    @Test
    fun `typographic quotes`() {
        assertEquals(emptyList<AnswerProblem>(), read(answer(parts(2, part("\"rest\"", all))).replace('"', '“')).problems)
    }

    @Test
    fun `an unknown name is asked about`() {
        val read = read(answer(parts(2, part("\"rest\"", """"Me":1,"Kate":1,"vadym ":2,"Я":1"""))))
        assertEquals(listOf("Kate"), read.unknownNames)
        // Kate is Anna; I am in it twice, so I have two of five parts.
        val split = reader.splits(read, mapOf("Kate" to EventParty.idOf(anna))).getValue(2)!!
        assertEquals(ShareRule.exact("48", pizza.total), split.me)
        assertEquals(listOf(EventParty.ME to "48", EventParty.idOf(anna) to "24"), split.people.map { it.accountId to (it.rule as ShareRule.Exact).amount.toPlainString() })
    }

    @Test
    fun `everybody has a name of their own`() {
        val names = EventNames(listOf(vadym, anna, anna.copy(id = 9), denys.copy(name = "me"), max.copy(name = " Max\nPower ")), "Я")
        assertEquals(listOf("Vadym", "Anna", "Anna 2", "me 2", "Max Power"), names.byPerson.values.toList())
        assertEquals(EventParty.idOf(anna.copy(id = 9)), names.partyOf("anna 2"))
        assertEquals(EventParty.ME, names.partyOf("Me"))
        assertEquals("Я", names.nameOf(null))
        assertNull(names.partyOf("Kate"))
    }
}
