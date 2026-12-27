package com.yehor.finora.domain.event

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.math.BigDecimal
import java.math.BigInteger
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What a pasted text turned out to be. */
sealed interface EventAnswer {
    /** There is no answer in the text. */
    data object Missing : EventAnswer

    /** The text is the prompt itself. */
    data object Prompt : EventAnswer

    /** It answers a question about another event. */
    data object OtherEvent : EventAnswer

    /** [unknownNames] have to be matched to people before [splits] can use them. */
    data class Read(val purchases: List<AnsweredPurchase>, val problems: List<AnswerProblem>, val unknownNames: List<String>) : EventAnswer
}

/** One part of a purchase: [amount] is null for "rest"; [weights] by the name the answer uses. */
data class AnsweredPart(val amount: BigDecimal?, val weights: Map<String, BigDecimal>)

data class AnsweredPurchase(val purchase: EventPurchase, val parts: List<AnsweredPart>)

/** Why one purchase of an answer can't be used; [purchase] is null when the event has no such purchase to split. */
data class AnswerProblem(val purchase: EventPurchase?, val reason: AnswerReason)

sealed interface AnswerReason {
    /** Not in the event, or split already. */
    data class NoSuchPurchase(val id: String) : AnswerReason

    /** It is in the answer more than once. */
    data object Repeated : AnswerReason

    /** A part has no amount, no people or something that isn't a number. */
    data object Unreadable : AnswerReason

    /** The parts are more ([difference] above 0) or less than the purchase. */
    data class WrongSum(val difference: Money) : AnswerReason
}

/**
 * Reads what an AI answered. It only says who shared which part of a purchase; every amount a person gets is worked out
 * here, and nothing is taken from a purchase that doesn't add up.
 */
class EventAnswerReader(private val event: Event, private val names: EventNames) {

    /** Reads the last answer in [text]; whatever is written around it is ignored. */
    fun read(text: String): EventAnswer {
        val found = answersIn(text.take(MAX_LENGTH))
        val last = found.indexOfLast { it?.get("event").text().equals(event.code, ignoreCase = true) }
        // Something newer that can't be read must not bring back the version it replaced.
        if (found.drop(last + 1).any { it == null }) return EventAnswer.Missing
        val codes = found.filterNotNull().map { it to it["event"].text() }
        val answer = found.getOrNull(last)
            ?: return when {
                codes.isEmpty() -> EventAnswer.Missing
                codes.all { it.second == EventPrompt.EXAMPLE_CODE } -> EventAnswer.Prompt
                else -> EventAnswer.OtherEvent
            }
        val open = event.unsplit.associateBy { it.id.toString() }
        val read = mutableListOf<AnsweredPurchase>()
        val problems = mutableListOf<AnswerProblem>()
        val seen = HashSet<Long>()
        (answer.getValue("purchases") as JsonArray).forEach { element ->
            val id = (element as? JsonObject)?.get("id").text()?.removePrefix("#")?.trim().orEmpty()
            val purchase = open[id]
            val parts = (element as? JsonObject)?.get("parts")?.let { partsOf(it, purchase?.total?.currency ?: return@let null) }
            when {
                purchase == null -> problems += AnswerProblem(null, AnswerReason.NoSuchPurchase(id))
                !seen.add(purchase.id) -> {
                    // Two versions of one purchase: neither can be trusted.
                    read.removeAll { it.purchase.id == purchase.id }
                    if (problems.none { it.purchase?.id == purchase.id }) problems += AnswerProblem(purchase, AnswerReason.Repeated)
                }
                parts == null -> problems += AnswerProblem(purchase, AnswerReason.Unreadable)
                else -> when (val wrong = wrongSum(purchase.total, parts)) {
                    null -> read += AnsweredPurchase(purchase, parts)
                    else -> problems += AnswerProblem(purchase, wrong)
                }
            }
        }
        val unknown = read.flatMap { it.parts }.flatMap { it.weights.keys }.distinct().filter { names.partyOf(it) == null }
        return EventAnswer.Read(read, problems, unknown)
    }

    /** How each purchase is shared, once [people] says who the unknown names are. */
    fun splits(answer: EventAnswer.Read, people: Map<String, Long> = emptyMap()): Map<Long, SplitDraft?> =
        answer.purchases.associate { (purchase, parts) ->
            purchase.id to draftOf(
                purchase,
                parts.map { part ->
                    // Two spellings of one person add up.
                    val weights = part.weights.entries.groupBy({ names.partyOf(it.key) ?: people.getValue(it.key) }, { it.value })
                    MatchedPart(part.amount, weights.mapValues { (_, all) -> all.reduce(BigDecimal::add) })
                },
            )
        }

    /** An [AnsweredPart] with people instead of names: the ids of [EventParty]. */
    private class MatchedPart(val amount: BigDecimal?, val weights: Map<Long, BigDecimal>) {
        val equally: Boolean get() = weights.values.all { it.compareTo(weights.values.first()) == 0 }
    }

    /** Null when the payer shares the purchase with nobody. */
    private fun draftOf(purchase: EventPurchase, parts: List<MatchedPart>): SplitDraft? {
        val payer = purchase.payer?.let { EventParty.idOf(it) } ?: EventParty.ME
        // The same people in equal weights everywhere stay "equally", so they follow the total when it changes later.
        val equal = parts.all { it.equally && it.weights.keys == parts.first().weights.keys }
        val rules: Map<Long, ShareRule> = if (equal) {
            parts.first().weights.mapValues { ShareRule.Equal }
        } else {
            amounts(purchase.total, parts, payer).mapValues { (_, minor) -> ShareRule.exact(Money(minor, purchase.total.currency), purchase.total) }
        }
        val order = (listOf(EventParty.ME) + event.people.map { EventParty.idOf(it) } + rules.keys).distinct() - payer
        val others = order.mapNotNull { id -> rules[id]?.let { SplitPerson(id, it) } }
        return if (others.isEmpty()) null else SplitDraft(rules[payer], others)
    }

    /** Everybody's sum over the [parts], rounded down; the lost minor units go to the payer, or to the first person. */
    private fun amounts(total: Money, parts: List<MatchedPart>, payer: Long): Map<Long, Long> {
        val set = parts.sumOf { it.amount?.minor(total) ?: 0 }
        val sums = parts.map { it.weights.values.reduce(BigDecimal::add) }
        // Exact fractions over one denominator: thirds of several parts must add up to whole amounts.
        val scale = parts.maxOf { part -> part.weights.values.maxOf { it.scale() } }
        fun BigDecimal.whole(): BigInteger = movePointRight(scale).toBigIntegerExact()
        val denominator = sums.fold(BigInteger.ONE) { product, sum -> product * sum.whole() }
        val numerators = LinkedHashMap<Long, BigInteger>()
        parts.forEachIndexed { i, share ->
            val minor = BigInteger.valueOf(share.amount?.minor(total) ?: (total.amountMinor - set))
            share.weights.forEach { (party, weight) ->
                val part = minor * weight.whole() * (denominator / sums[i].whole())
                numerators[party] = (numerators[party] ?: BigInteger.ZERO) + part
            }
        }
        val shares = numerators.mapValuesTo(LinkedHashMap()) { (_, numerator) -> (numerator / denominator).toLong() }
        val left = total.amountMinor - shares.values.sum()
        val lucky = if (payer in shares) payer else shares.keys.first()
        shares[lucky] = shares.getValue(lucky) + left
        return shares.filterValues { it > 0 }
    }

    /** Null when the parts make up the purchase. */
    private fun wrongSum(total: Money, parts: List<AnsweredPart>): AnswerReason? {
        val amounts = parts.mapNotNull { it.amount }
        if (parts.size - amounts.size > 1) return AnswerReason.Unreadable
        if (amounts.any { it.minor(total) == null }) return AnswerReason.Unreadable
        val difference = amounts.sumOf { it.minor(total)?.toBigDecimal() ?: BigDecimal.ZERO } - total.amountMinor.toBigDecimal()
        val fits = if (amounts.size < parts.size) difference.signum() <= 0 else difference.signum() == 0
        if (fits) return null
        return AnswerReason.WrongSum(Money(difference.min(LIMIT).max(LIMIT.negate()).toLong(), total.currency))
    }

    /** This amount in minor units; null when the currency has no such amount. */
    private fun BigDecimal.minor(total: Money): Long? =
        runCatching { movePointRight(total.currency.scale).longValueExact() }.getOrNull()

    private fun partsOf(element: JsonElement, currency: Currency): List<AnsweredPart>? =
        (element as? JsonArray)?.map { partOf(it, currency) ?: return null }?.takeIf { it.isNotEmpty() }

    private fun partOf(element: JsonElement, currency: Currency): AnsweredPart? {
        val part = element as? JsonObject ?: return null
        val amountText = part["amount"].text() ?: return null
        val amount = if (amountText.equals("rest", ignoreCase = true)) null else amountOf(amountText, currency)?.takeIf { it.signum() > 0 } ?: return null
        val weights = (part["for"] as? JsonObject)?.mapValues { (_, weight) ->
            weight.text()?.trim()?.takeIf { WEIGHT.matches(it) }?.toBigDecimalOrNull() ?: return null
        }?.filterValues { it.signum() > 0 }
        return AnsweredPart(amount, weights?.takeIf { it.isNotEmpty() } ?: return null)
    }

    /**
     * "120.00", "120,5" or "120 PLN". Anything that could be read in two ways, such as "1,000", or "1.000" in a currency
     * with cents, is refused instead of guessed; so is another currency.
     */
    private fun amountOf(text: String, currency: Currency): BigDecimal? {
        val number = text.trim().removeSuffix(currency.code).removeSuffix(currency.symbol).trim()
        if (!AMOUNT.matches(number)) return null
        val decimals = number.length - 1 - number.indexOfAny(charArrayOf('.', ',')).let { if (it < 0) number.length - 1 else it }
        val mostDecimals = if (',' in number) 2 else maxOf(2, currency.scale)
        return if (decimals > mostDecimals) null else number.replace(',', '.').toBigDecimalOrNull()
    }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it != JsonNull }?.contentOrNull

    /** Every answer in [text], in order; null stands for one that is broken or cut off. */
    private fun answersIn(text: String): List<JsonObject?> {
        val found = mutableListOf<JsonObject?>()
        var attempts = 0
        var at = text.indexOf('{')
        while (at >= 0 && attempts++ < MAX_ATTEMPTS) {
            val end = endOfObject(text, at)
            val block = text.substring(at, if (end < 0) text.length else end)
            // Text copied out of a chat may have typographic quotes instead of a code block's plain ones.
            val parsed = if (end < 0) null else parse(block) ?: parse(block.replace(QUOTES, "\""))
            when {
                parsed != null -> if (parsed["purchases"] is JsonArray) found += parsed
                ANSWER_START.containsMatchIn(block) -> found += null
            }
            at = text.indexOf('{', if (parsed != null) end else at + 1)
        }
        return found
    }

    /** The position after the brace that closes the one at [start], or -1. */
    private fun endOfObject(text: String, start: Int): Int {
        var depth = 0
        var quoted = false
        var i = start
        while (i < text.length) {
            when (text[i]) {
                '\\' -> if (quoted) i++
                '"' -> quoted = !quoted
                '{' -> if (!quoted) depth++
                '}' -> if (!quoted && --depth == 0) return i + 1
            }
            i++
        }
        return -1
    }

    private fun parse(text: String): JsonObject? =
        runCatching { JSON.parseToJsonElement(text) as? JsonObject }.getOrNull()

    private companion object {
        /** Far more than any answer; a clipboard can hold anything. */
        const val MAX_LENGTH = 200_000
        const val MAX_ATTEMPTS = 200
        val LIMIT = Long.MAX_VALUE.toBigDecimal()
        val AMOUNT = Regex("""\d{1,18}([.,]\d{1,4})?""")
        val WEIGHT = Regex("""\d{1,6}(\.\d{1,6})?""")
        val QUOTES = Regex("[“”„«»]")

        /** How an answer begins, whatever became of the rest of it. */
        val ANSWER_START = Regex("""^\{\s*["“”„«]event["“”»]\s*:""")

        @OptIn(ExperimentalSerializationApi::class)
        val JSON = Json {
            allowTrailingComma = true
            allowComments = true
        }
    }
}
