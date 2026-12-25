package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.operations.AccountShelfRow
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.DateShelfRow
import com.yehor.finora.ui.operations.NoteShelfRow
import com.yehor.finora.ui.operations.SplitRowState
import com.yehor.finora.ui.operations.SplitShelfRow
import com.yehor.finora.ui.operations.TagsShelfRow
import com.yehor.finora.ui.operations.accountSupporting
import java.time.LocalDate
import java.time.LocalTime

/** Anchors of [ExpenseDetailsCard]. */
internal const val EXPENSE_CATEGORY_ANCHOR = "expense:category"
internal const val EXPENSE_SPLIT_ANCHOR = "expense:split"

/** What the clock of the drawn phone says. */
internal val PhoneTime: LocalTime = LocalTime.of(9, 41)

/**
 * All details of an expense from [account] in one card, for a scene that opens or finishes one. With [after] the account
 * row says what the balance will be, as the form does for a new expense; [split] adds the last row, "Split".
 */
@Composable
internal fun GuideScene.ExpenseDetailsCard(
    account: Account,
    balance: String,
    category: Category?,
    description: String,
    after: String? = null,
    date: LocalDate = LocalDate.now(),
    time: LocalTime = PhoneTime,
    split: SplitRowState = SplitRowState.Hidden,
    people: List<Account> = emptyList(),
) {
    val symbols = sampleSymbols()
    val (supporting, isError) = accountSupporting(archived = false, money(balance), after?.let { money(it) }, symbols)
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        AccountShelfRow(stringResource(R.string.transaction_form_account), account, money(balance), symbols, supporting, isError, {})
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
        TagsShelfRow(emptyList(), emptySet(), emptyList(), {}, {}, {})
        if (split != SplitRowState.Hidden) {
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            Box(Modifier.anchor(EXPENSE_SPLIT_ANCHOR)) {
                SplitShelfRow(split, people.map { PickableAccount(it, isArchivedOriginal = false) }, onOpen = {}, onRemove = {})
            }
        }
    }
}
