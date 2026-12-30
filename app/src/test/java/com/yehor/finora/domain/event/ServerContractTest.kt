package com.yehor.finora.domain.event

import com.yehor.finora.domain.event.EventFixture.anna
import com.yehor.finora.domain.event.EventFixture.denys
import com.yehor.finora.domain.event.EventFixture.event
import com.yehor.finora.domain.event.EventFixture.mine
import com.yehor.finora.domain.event.EventFixture.rates
import com.yehor.finora.domain.event.EventFixture.theirs
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The server shows Claude what a split will be before the phone works it out. The same examples are tested there
 * (server/tests/test_money.py), so the two can't drift apart.
 */
class ServerContractTest {
    private val people = listOf(denys, vadym, anna)

    @Test
    fun `shares are what the server previews`() {
        examples("split-examples.json").forEach { example ->
            val name = example.text("name")
            val total = Money(example.getValue("total").jsonPrimitive.long, CurrencyRegistry.get(example.text("currency")))
            val payer = people.find { it.name == example.text("payer") }
            val purchase = payer?.let { theirs(1, it, total) } ?: mine(1, total)
            val event = event(listOf(purchase), people)
            val reader = EventAnswerReader(event, EventNames(people, "me"))

            val answer = reader.read(answerOf(event, example.getValue("parts").jsonArray)) as EventAnswer.Read
            val difference = example["difference"]?.jsonPrimitive?.long
            if (difference != null) {
                assertEquals(name, AnswerReason.WrongSum(Money(difference, total.currency)), answer.problems.single().reason)
                return@forEach
            }

            assertEquals(name, emptyList<AnswerProblem>(), answer.problems)
            val draft = reader.splits(answer).getValue(1)!!
            val split = SplitCalculator.resolve(draft, total, { total.currency }, rates)
            val shares = (listOf((payer?.name ?: "me") to split.mine) + split.people.map { nameOf(it.accountId) to it.share })
                .associate { (who, share) -> who to share.amountMinor }.filterValues { it != 0L }
            assertEquals(name, example.getValue("shares").jsonObject.mapValues { it.value.jsonPrimitive.long }, shares)
            assertEquals(name, example.getValue("equal").jsonPrimitive.boolean, draft.people.all { it.rule is ShareRule.Equal })
        }
    }

    @Test
    fun `payments are what the server tells the guests`() {
        examples("settle-examples.json").forEach { example ->
            val balances = example.getValue("balances").jsonArray.mapIndexed { i, balance -> i.toLong() to balance.jsonPrimitive.long }.toMap()
            val payments = example.getValue("payments").jsonArray.map { payment ->
                val (from, to, amount) = payment.jsonArray.map { it.jsonPrimitive.long }
                Settlement(from, to, amount)
            }
            assertEquals(example.text("name"), payments, FewestTransfers.settle(balances))
        }
    }

    private fun nameOf(partyId: Long) = people.find { EventParty.idOf(it) == partyId }?.name ?: "me"

    private fun answerOf(event: Event, parts: JsonArray): String = buildJsonObject {
        put("event", event.code)
        put("purchases", buildJsonArray { add(buildJsonObject { put("id", 1); put("parts", parts) }) })
    }.toString()

    private fun examples(file: String): List<JsonObject> {
        // Unit tests run in the module's folder.
        val examples = Json.parseToJsonElement(File("../server/contract/$file").readText()).jsonObject.getValue("examples").jsonArray
        assertTrue(examples.isNotEmpty())
        return examples.map(JsonElement::jsonObject)
    }

    private fun JsonObject.text(key: String) = (getValue(key) as JsonPrimitive).content
}
