package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.FinoraBadge
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.operations.AccountShelfRow
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.RecentCategoriesRow
import com.yehor.finora.ui.operations.ShelfIcon
import com.yehor.finora.ui.operations.ShelfRow
import com.yehor.finora.ui.operations.ShelfValue

/** Anchors of [ExpenseDetails]. */
internal const val EXPENSE_RECENT_ANCHOR = "expense:recent"
internal const val EXPENSE_SAVE_ANCHOR = "expense:save"

/** The categories the form offers with one tap. */
@Composable
internal fun sampleRecentCategories(): List<Category> =
    listOf("groceries", "restaurants_cafes", "taxi", "pharmacy", "clothing").map { sampleCategory(it) }

/**
 * The second stage of a new expense, for a [SceneSheet]: the account, the [chosen] category (none yet when null), the
 * date, the [description], the [tag] and the save button. [aboveSave] is what stands between the rows and the button.
 */
@Composable
internal fun GuideScene.ExpenseDetails(
    account: Account,
    balance: Money,
    chosen: Category?,
    description: String = "",
    tag: String? = null,
    aboveSave: @Composable () -> Unit = { RecentCategories(chosen) },
) {
    val tree = CategoryTree(sampleRecentCategories())
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        AccountShelfRow(
            stringResource(R.string.transaction_form_account),
            account,
            balance,
            sampleSymbols(),
            supporting = null,
            supportingIsError = false,
            onClick = {},
        )
        CategoryShelfRow(tree, CategoryType.EXPENSE, chosen?.id, showUncategorized = false, showError = false, onClick = {})
        ShelfRow({ ShelfIcon(AppIcons.Calendar) }, stringResource(R.string.transaction_form_date), {}, trailing = {
            ShelfValue(stringResource(R.string.transactions_day_today))
        })
        ShelfRow({ ShelfIcon(AppIcons.Edit) }, stringResource(R.string.transaction_form_merchant_description), {}, trailing = {
            ShelfValue(description)
        })
        ShelfRow({ ShelfIcon(AppIcons.Tag) }, stringResource(R.string.transaction_form_tags), {}, trailing = {
            if (tag != null) FinoraBadge("#$tag")
        })
    }
    aboveSave()
    PrimaryButton(stringResource(R.string.editor_save_expense), {}, Modifier.anchor(EXPENSE_SAVE_ANCHOR), enabled = chosen != null)
}

@Composable
private fun GuideScene.RecentCategories(chosen: Category?) {
    val recent = sampleRecentCategories()
    Box {
        RecentCategoriesRow(CategoryTree(recent), CategoryType.EXPENSE, chosen?.id, recent.map { it.id }, {}, null)
        FirstRecentAnchor(EXPENSE_RECENT_ANCHOR)
    }
}
