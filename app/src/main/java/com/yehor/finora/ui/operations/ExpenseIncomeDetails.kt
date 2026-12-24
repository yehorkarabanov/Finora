package com.yehor.finora.ui.operations

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.AmountParseResult
import com.yehor.finora.domain.money.AmountParser
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionKind
import java.text.DecimalFormatSymbols

/** The CTA says what is missing while it is disabled, otherwise "Save expense" / "Save income". */
@Composable
internal fun expenseIncomeCtaLabel(state: TransactionEditUiState): String {
    val isIncome = state.kind == TransactionKind.INCOME
    val blocker = when {
        state.canSave -> null
        TransactionDraftError.AMOUNT_EMPTY in state.errors -> R.string.transaction_form_error_amount_empty
        state.selectedAccountId == null -> R.string.transaction_form_error_account_missing
        TransactionDraftError.PAYMENT_TOO_MUCH in state.errors -> R.string.payment_too_much_short
        TransactionDraftError.PAYMENT_AMOUNT_MISSING in state.errors -> R.string.payment_missing
        TransactionDraftError.CATEGORY_MISSING in state.errors -> R.string.transaction_form_error_category_missing
        TransactionDraftError.SPLIT_FROM_DEBT in state.errors -> R.string.split_from_debt
        TransactionDraftError.SPLIT_TOO_MUCH in state.errors -> R.string.split_too_much_short
        TransactionDraftError.SPLIT_AMOUNT_MISSING in state.errors -> R.string.split_enter_recorded_any
        TransactionDraftError.DEBTS_DONT_FIT in state.errors || TransactionDraftError.MAIN_PAYS_NOTHING in state.errors -> R.string.payment_check
        else -> null
    }
    return stringResource(blocker ?: if (isIncome) R.string.editor_save_income else R.string.editor_save_expense)
}

/** The details rows of an Expense / Income: schedule link, grouped card with the fields, recent categories. */
@Composable
internal fun ColumnScope.ExpenseIncomeDetailsBody(
    state: TransactionEditUiState,
    actions: ExpenseIncomeActions,
    pickers: ExpenseIncomePickerState,
    onNavigateCreateCategory: ((String) -> Unit)?,
    onOpenSchedule: ((Long) -> Unit)?,
) {
    val isIncome = state.kind == TransactionKind.INCOME
    val categoryType = if (isIncome) CategoryType.INCOME else CategoryType.EXPENSE
    val tree = remember(state.categories) { CategoryTree(state.categories) }
    val selectedAccount = state.selectedAccount
    val symbols = remember { DecimalFormatSymbols.getInstance() }

    val parsedMinor = (AmountParser.parse(state.amountText, state.currency) as? AmountParseResult.Value)?.minor
    val balance = selectedAccount?.let { state.balances[it.id] }
    val balanceAfter = if (!state.isEdit && balance != null && parsedMinor != null && parsedMinor > 0) {
        runCatching {
            val delta = Money(parsedMinor, balance.currency)
            if (isIncome) balance + delta else balance - delta
        }.getOrNull()
    } else {
        null
    }

    val scheduleId = state.recurringScheduleId
    val scheduleName = state.recurringScheduleName
    if (scheduleId != null && scheduleName != null && onOpenSchedule != null) {
        // TextAction has no icon slot and this is its only user, so the pill is composed here.
        val interaction = remember { MutableInteractionSource() }
        Row(
            Modifier
                .heightIn(min = FinoraSize.touch)
                .pressScale(interaction)
                .clip(PillShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = { onOpenSchedule(scheduleId) },
                )
                .padding(horizontal = FinoraSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        ) {
            Icon(AppIcons.Recurring, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.transaction_form_created_by_schedule, scheduleName),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    GroupedCard(Modifier.fillMaxWidth()) {
        val payment = state.severalPay
        if (payment != null) {
            PaymentShelfRow(payment, state.resolvedPayment, state.paymentPlan, selectedAccount, state.paymentAccounts, onOpen = { pickers.payment = true })
        } else {
            val (accountNote, accountNoteIsError) = accountSupporting(
                archived = selectedAccount?.status == AccountStatus.ARCHIVED,
                balance = balance,
                balanceAfter = balanceAfter,
                symbols = symbols,
            )
            AccountShelfRow(
                label = stringResource(R.string.transaction_form_account),
                account = selectedAccount,
                balance = balance,
                symbols = symbols,
                supporting = accountNote,
                supportingIsError = accountNoteIsError,
                onClick = { pickers.account = true },
            )
        }
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        CategoryShelfRow(
            tree = tree,
            categoryType = categoryType,
            selectedCategoryId = state.selectedCategoryId,
            showUncategorized = state.isEdit && !state.hadCategoryBefore,
            showError = TransactionDraftError.CATEGORY_MISSING in state.errors && state.amountText.isNotBlank(),
            onClick = { pickers.category = true },
        )
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        DateShelfRow(
            date = state.date,
            time = state.time,
            isFuture = TransactionDraftError.DATE_IN_FUTURE in state.errors,
            onOpenPicker = { pickers.dateTime = true },
            onDateChange = actions.onDateChange,
            onTimeChange = actions.onTimeChange,
        )
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        NoteShelfRow(
            label = stringResource(R.string.transaction_form_merchant_description),
            hint = stringResource(R.string.transaction_form_description_hint),
            description = state.description,
            isTooLong = TransactionDraftError.DESCRIPTION_TOO_LONG in state.errors,
            onChange = actions.onDescriptionChange,
        )
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        TagsShelfRow(
            allTags = state.allTags,
            selectedTagIds = state.selectedTagIds,
            pendingTagNames = state.pendingTagNames,
            onToggleTag = actions.onToggleTag,
            onAddPendingTag = actions.onAddPendingTag,
            onRemovePendingTag = actions.onRemovePendingTag,
        )
        if (state.splitRow != SplitRowState.Hidden) {
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            SplitShelfRow(state.splitRow, state.splitPeople, onOpen = { pickers.split = true }, onRemove = actions.onRemoveSplit)
        }
    }
    RecentCategoriesRow(
        tree = tree,
        categoryType = categoryType,
        selectedCategoryId = state.selectedCategoryId,
        recentCategoryIds = state.recentCategoryIds,
        onSelectRecent = actions.onCategoryChange,
        onCreateCategory = onNavigateCreateCategory?.let { create -> { create(categoryType.name) } },
    )
}

/** "Save and add another" (new operations only) and the save CTA. */
@Composable
internal fun ColumnScope.ExpenseIncomeDetailsFooter(
    state: TransactionEditUiState,
    ctaLabel: String,
    onSave: () -> Unit,
    addAnother: Boolean,
    onAddAnotherChange: (Boolean) -> Unit,
) {
    if (!state.isEdit) AddAnotherRow(addAnother, onAddAnotherChange)
    Spacer(Modifier.height(FinoraSpacing.sm))
    PrimaryButton(ctaLabel, onClick = onSave, enabled = state.canSave)
}
