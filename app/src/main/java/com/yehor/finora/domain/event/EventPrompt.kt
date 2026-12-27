package com.yehor.finora.domain.event

import java.time.Instant
import java.time.ZoneId

/**
 * The names an AI uses for the people of an event. Everybody has a name of their own: a second Anna is "Anna 2", and
 * nobody but me is "Me".
 */
class EventNames(people: List<EventPerson>, /** What I am called in the prompt. */ val me: String) {
    /** The name to use for each person, in the event's order. */
    val byPerson: Map<Long, String>
    private val parties: Map<String, Long>

    init {
        val taken = (ME_WORDS + me).associate { it.key() to EventParty.ME }.toMutableMap()
        byPerson = people.associate { person ->
            val name = generateSequence(1) { it + 1 }
                .map { if (it == 1) person.name.oneLine() else "${person.name.oneLine()} $it" }
                .first { it.key() !in taken }
            taken[name.key()] = EventParty.idOf(person)
            person.id to name
        }
        parties = taken
    }

    /** The party called [name], whatever its case; null for someone the event doesn't have. */
    fun partyOf(name: String): Long? = parties[name.key()]

    fun nameOf(payer: EventPerson?): String = if (payer == null) me else byPerson.getValue(payer.id)

    private fun String.key() = trim().lowercase()

    private companion object {
        /** An answer may translate my name. */
        val ME_WORDS = listOf("Me", "I", "Я")
    }
}

/** The parts of the prompt that come from the event; the wording around them is a string resource. */
data class EventPromptParts(
    /** One line per person, me first. */
    val people: String,
    /** One line per purchase: its number, amount, payer, date and note. Nothing else about my money. */
    val purchases: String,
    /** The form of the answer, filled with this event's numbers and names, but not with its code. */
    val example: String,
)

object EventPrompt {
    /**
     * Stands in the example instead of the event's code. No event has it, so a pasted prompt is never taken for an
     * answer (see [EventAnswer.Prompt]).
     */
    const val EXAMPLE_CODE = "CODE"

    /** [planned] says who shares a purchase so far; one that is for everybody says nothing. */
    fun parts(
        purchases: List<EventPurchase>,
        people: List<EventPerson>,
        names: EventNames,
        paid: (name: String) -> String,
        planned: (names: String) -> String,
        zone: ZoneId,
    ): EventPromptParts {
        val everybody = listOf(names.me) + names.byPerson.values
        val first = purchases.minByOrNull { it.occurredAt }
        return EventPromptParts(
            people = everybody.joinToString("\n") { "- $it" },
            purchases = purchases.sortedWith(compareBy({ it.occurredAt }, { it.id })).joinToString("\n") { purchase ->
                listOfNotNull(
                    "#${purchase.id}",
                    "${purchase.total.toPlainString()} ${purchase.total.currency.code}",
                    paid(names.nameOf(purchase.payer)),
                    Instant.ofEpochMilli(purchase.occurredAt).atZone(zone).toLocalDate().toString(),
                    (purchase.note ?: purchase.category?.name)?.oneLine(),
                    plan(purchase, people, names)?.let(planned),
                ).joinToString(" · ")
            },
            example = example(first?.id ?: 1, everybody),
        )
    }

    /** "Vadym, Anna", or with their amounts once those were set; null while nobody was chosen. */
    private fun plan(purchase: EventPurchase, people: List<EventPerson>, names: EventNames): String? {
        if (purchase.plan == null) return null
        val exact = !purchase.draft(people).isSimple()
        return purchase.parties(people).filter { it.takesPart }.joinToString { party ->
            names.nameOf(party.person) + if (exact) " ${party.share?.toPlainString()}" else ""
        }
    }

    private fun example(id: Long, names: List<String>): String {
        fun weights(people: List<String>, first: Int) = people.withIndex().joinToString(", ") { (i, name) -> "${quote(name)}: ${if (i == 0) first else 1}" }
        return """
            {
              "event": "$EXAMPLE_CODE",
              "purchases": [
                { "id": $id, "parts": [
                  { "what": "drinks", "amount": "12.50", "for": { ${weights(names.take(2).reversed(), 2)} } },
                  { "what": "food", "amount": "rest", "for": { ${weights(names, 1)} } }
                ] }
              ]
            }
        """.trimIndent()
    }

    private fun quote(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

private val SPACES = Regex("\\s+")

private fun String.oneLine() = trim().replace(SPACES, " ")
