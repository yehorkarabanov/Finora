package com.yehor.finora.domain.tag

import java.text.Collator
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class TagSuggestionsTest {
    private val tags = listOf(
        Tag(1, "alpha", null, 0),
        Tag(2, "beta", null, 0),
        Tag(3, "gamma", null, 0),
        Tag(4, "delta", null, 0),
        Tag(5, "eps", null, 0),
    )
    private val order: Comparator<in String> = Collator.getInstance(Locale.ENGLISH)

    private fun names(list: List<Tag>) = list.map { it.name }

    private fun rank(
        usage: List<TagUsage>,
        accountId: Long?,
        categoryId: Long?,
        selected: Set<Long> = emptySet(),
    ) = names(TagSuggestions.rank(tags, usage, accountId, categoryId, selected, order))

    @Test
    fun tierOneBeatsTierTwoBeatsTierThree() {
        val usage = listOf(
            TagUsage(3, 10, 1, 1),
            TagUsage(2, 10, 2, 9),
            TagUsage(1, 20, 1, 9),
        )
        assertEquals(
            listOf("gamma", "beta", "alpha", "delta", "eps"),
            rank(usage, accountId = 1, categoryId = 10),
        )
    }

    @Test
    fun recencyInsideTier() {
        val usage = listOf(TagUsage(2, 10, 1, 5), TagUsage(1, 10, 1, 7))
        assertEquals(
            listOf("alpha", "beta", "delta", "eps", "gamma"),
            rank(usage, 1, 10),
        )
        val usage2 = listOf(TagUsage(2, 10, 1, 7), TagUsage(1, 10, 1, 5))
        assertEquals(
            listOf("beta", "alpha", "delta", "eps", "gamma"),
            rank(usage2, 1, 10),
        )
    }

    @Test
    fun tieWithinTierIsAlphabetical() {
        val usage = listOf(TagUsage(2, 10, 1, 5), TagUsage(1, 10, 1, 5))
        assertEquals(
            listOf("alpha", "beta", "delta", "eps", "gamma"),
            rank(usage, 1, 10),
        )
    }

    @Test
    fun bestTierWinsForMixedHistory() {
        val usage = listOf(
            TagUsage(4, 10, 2, 100),
            TagUsage(4, 10, 1, 1),
            TagUsage(3, 10, 1, 50),
        )
        assertEquals(
            listOf("gamma", "delta", "alpha", "beta", "eps"),
            rank(usage, 1, 10),
        )
    }

    @Test
    fun transferUsesSourceAccount() {
        val usage = listOf(TagUsage(2, null, 1, 5), TagUsage(2, null, 2, 5))
        assertEquals(
            listOf("beta", "alpha", "delta", "eps", "gamma"),
            rank(usage, accountId = 2, categoryId = null),
        )
    }

    @Test
    fun noAccountSkipsAccountTiers() {
        val usage = listOf(TagUsage(1, 20, 1, 9), TagUsage(2, 10, 2, 1))
        assertEquals(
            listOf("beta", "alpha", "delta", "eps", "gamma"),
            rank(usage, accountId = null, categoryId = 10),
        )
    }

    @Test
    fun nullCategorySkipsCategoryTiers() {
        val usage = listOf(TagUsage(3, null, 2, 9))
        assertEquals(
            listOf("alpha", "beta", "delta", "eps", "gamma"),
            rank(usage, accountId = 1, categoryId = null),
        )
    }

    @Test
    fun noUsageIsAlphabetical() {
        assertEquals(
            listOf("alpha", "beta", "delta", "eps", "gamma"),
            rank(emptyList(), 1, 10),
        )
    }

    @Test
    fun selectedTagsAreKeptAtTheEnd() {
        val usage = listOf(TagUsage(3, 10, 1, 5))
        val result = TagSuggestions.rank(tags, usage, 1, 10, setOf(1L), order)
        assertEquals(listOf("gamma", "beta", "delta", "eps", "alpha"), names(result))
        assertEquals(5, result.size)
    }

    @Test
    fun unknownTagIdInUsageIsIgnored() {
        val usage = listOf(TagUsage(99, 10, 1, 5))
        assertEquals(
            listOf("alpha", "beta", "delta", "eps", "gamma"),
            rank(usage, 1, 10),
        )
    }
}
