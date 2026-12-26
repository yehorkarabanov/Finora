package com.yehor.finora.ui.events

import com.yehor.finora.domain.split.save
import com.yehor.finora.domain.split.splitDraftFrom

// What was chosen on the split page as plain text, for a restart of the app. An answer's report is not kept: the shares
// it filled in are.

private const val DRAFT = "D"
private const val SKIPPED = "S"
private const val CATEGORY = "C"

/** One text per choice: its kind, the purchase, and the split or the category. */
internal fun EventSplitInput.save(): ArrayList<String> = ArrayList(
    drafts.map { (id, draft) -> "$DRAFT $id ${draft?.save().orEmpty()}" } +
        skipped.map { "$SKIPPED $it " } +
        categories.map { (id, category) -> "$CATEGORY $id $category" },
)

internal fun eventSplitInputFrom(saved: List<String>): EventSplitInput {
    val choices = saved.map { text ->
        val (kind, id, value) = text.split(' ', limit = 3)
        Triple(kind, id.toLong(), value)
    }.groupBy { it.first }
    return EventSplitInput(
        drafts = choices[DRAFT].orEmpty().associate { (_, id, text) -> id to text.ifEmpty { null }?.let(::splitDraftFrom) },
        skipped = choices[SKIPPED].orEmpty().map { it.second }.toSet(),
        categories = choices[CATEGORY].orEmpty().associate { (_, id, category) -> id to category.toLong() },
    )
}
