package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.operations.AccountShelfRow
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.DateShelfRow
import com.yehor.finora.ui.operations.NoteShelfRow
import com.yehor.finora.ui.operations.RecentCategoriesRow
import com.yehor.finora.ui.operations.SplitRowState
import com.yehor.finora.ui.operations.SplitShelfRow
import com.yehor.finora.ui.operations.TagsShelfRow
import com.yehor.finora.ui.operations.accountSupporting
import java.time.LocalDate
import java.time.LocalTime

/** Anchors of [ExpenseDetailsCard]. */
internal const val EXPENSE_CATEGORY_ANCHOR = "expense:category"
internal const val EXPENSE_SPLIT_ANCHOR = "expense:split"

/** Anchors of [ExpenseDetails]. */
internal const val EXPENSE_RECENT_ANCHOR = "expense:recent"
internal const val EXPENSE_SAVE_ANCHOR = "expense:save"

private const val TAG_ID = 1L

/** What the clock of the drawn phone says. */
internal val PhoneTime: LocalTime = LocalTime.of(9, 41)

/** The categories the form offers with one tap. */
@Composable
internal fun sampleRecentCategories(): List<Category> =
    listOf("groceries", "restaurants_cafes", "taxi", "pharmacy", "clothing").map { sampleCategory(it) }

/**
 * The second stage of a new expense, for a [SceneSheet]: its details with the [category] chosen (none yet when null) and
 * the save button. [aboveSave] is what stands between the two.
 */
@Composable
internal fun GuideScene.ExpenseDetails(
    account: Account,
    after: String,
    category: Category?,
    description: String = "",
    tag: String? = null,
    aboveSave: @Composable () -> Unit = { RecentCategories(category) },
) {
    ExpenseDetailsCard(account, category, description, after, tag = tag)
    aboveSave()
    SaveExpense(Modifier.anchor(EXPENSE_SAVE_ANCHOR), enabled = category != null)
}

/** The button under the details of an expense. */
@Composable
internal fun SaveExpense(modifier: Modifier = Modifier, enabled: Boolean = true) =
    PrimaryButton(stringResource(R.string.editor_save_expense), {}, modifier, enabled = enabled)

@Composable
private fun GuideScene.RecentCategories(chosen: Category?) {
    val recent = sampleRecentCategories()
    Box {
        RecentCategoriesRow(CategoryTree(recent), CategoryType.EXPENSE, chosen?.id, recent.map { it.id }, {}, null)
        FirstRecentAnchor(EXPENSE_RECENT_ANCHOR)
    }
}

/**
 * All details of an expense from [account], my card or somebody's debt, in one group, for a scene that opens or finishes one.
 * With [after] the account row says what its [balance] will be, as the form does for a new expense; [split] adds the last
 * row, "Split" or "Debt transfer".
 */
@Composable
internal fun GuideScene.ExpenseDetailsCard(
    account: Account,
    category: Category?,
    description: String,
    after: String? = null,
    date: LocalDate = LocalDate.now(),
    time: LocalTime = PhoneTime,
    tag: String? = null,
    split: SplitRowState = SplitRowState.Hidden,
    people: List<Account> = emptyList(),
    balance: Money = money(CARD_BALANCE),
) {
    val symbols = sampleSymbols()
    val (supporting, isError) = accountSupporting(archived = false, balance, after?.let { money(it) }, symbols)
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        AccountShelfRow(stringResource(R.string.transaction_form_account), account, balance, symbols, supporting, isError, {})
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        Box(Modifier.anchor(EXPENSE_CATEGORY_ANCHOR)) {
            CategoryShelfRow(
                CategoryTree(listOfNotNull(category)),
                CategoryType.EXPENSE,
                category?.id,
                showUncategorized = false,
                showError = false,
                onClick = {},
            )
        }
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        DateShelfRow(date, time, isFuture = false, onOpenPicker = {}, onDateChange = {}, onTimeChange = {})
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        NoteShelfRow(
            stringResource(R.string.transaction_form_merchant_description),
            stringResource(R.string.transaction_form_description_hint),
            description,
            isTooLong = false,
            onChange = {},
        )
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        TagsShelfRow(listOfNotNull(tag).map { sampleTag(TAG_ID, it) }, setOf(TAG_ID), emptyList(), {}, {}, {})
        if (split != SplitRowState.Hidden) {
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            Box(Modifier.anchor(EXPENSE_SPLIT_ANCHOR)) {
                SplitShelfRow(split, people.map { PickableAccount(it, isArchivedOriginal = false) }, onOpen = {})
            }
        }
    }
}
