package com.yehor.finora.domain.tag

import java.text.Collator
import java.util.Locale

/** One historical use of a tag: the category/account of the transaction and when it happened. */
data class TagUsage(
    val tagId: Long,
    val categoryId: Long?,
    val accountId: Long,
    val lastUsed: Long,
)

object TagSuggestions {
    private const val NO_MATCH_TIER = 4

    private data class Rank(val tier: Int, val score: Long)

    /**
     * Returns every tag exactly once: unselected tags ranked by relevance to the chosen
     * account/category, followed by the selected tags in [nameOrder].
     *
     * Tiers: 1 = same category and account, 2 = same category, 3 = same account, 4 = no match.
     * Within a tier, the most recently used comes first, then by name.
     */
    fun rank(
        tags: List<Tag>,
        usage: List<TagUsage>,
        accountId: Long?,
        categoryId: Long?,
        selected: Set<Long>,
        nameOrder: Comparator<in String> = Collator.getInstance(Locale.getDefault()),
    ): List<Tag> {
        val usageByTag = usage.groupBy { it.tagId }
        val byName = Comparator<Tag> { a, b -> nameOrder.compare(a.name, b.name) }
        val (chosen, candidates) = tags.partition { it.id in selected }

        val ranks = candidates.associate { it.id to rankOf(usageByTag[it.id].orEmpty(), accountId, categoryId) }
        val ranked = candidates.sortedWith(
            compareBy<Tag> { ranks.getValue(it.id).tier }
                .thenByDescending { ranks.getValue(it.id).score }
                .then(byName),
        )
        return ranked + chosen.sortedWith(byName)
    }

    private fun rankOf(rows: List<TagUsage>, accountId: Long?, categoryId: Long?): Rank {
        fun best(tier: Int, matches: (TagUsage) -> Boolean): Rank? =
            rows.filter(matches).maxOfOrNull { it.lastUsed }?.let { Rank(tier, it) }

        return (if (categoryId != null && accountId != null) {
            best(1) { it.categoryId == categoryId && it.accountId == accountId }
        } else {
            null
        })
            ?: categoryId?.let { c -> best(2) { it.categoryId == c } }
            ?: accountId?.let { a -> best(3) { it.accountId == a } }
            ?: Rank(NO_MATCH_TIER, 0L)
    }
}
