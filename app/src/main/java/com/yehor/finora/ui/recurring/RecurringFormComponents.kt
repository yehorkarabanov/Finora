package com.yehor.finora.ui.recurring

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.layout.trimTarget
import com.yehor.finora.designsystem.component.sheet.DateSheet
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.domain.operation.TransactionKind
import java.time.LocalDate

// Building blocks of the schedule form. Rows, pills, the amount hero and the keypad are the transaction
// editor's (operations package), so both forms look and behave alike.

/** The delete confirmation, shared by the detail screen and the edit form. */
@Composable
internal fun RecurringDeleteAlert(generatedCount: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    FinoraAlert(
        title = stringResource(R.string.recurring_delete_title),
        text = if (generatedCount == 0) {
            stringResource(R.string.recurring_delete_body_none)
        } else {
            pluralStringResource(R.plurals.recurring_delete_body, generatedCount, generatedCount)
        },
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_delete),
        destructive = true,
    )
}

// ---------------------------------------------------------------------------
// Interval stepper
// ---------------------------------------------------------------------------

/** Round 48dp stepper button. */
@Composable
internal fun FormStepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    RoundIconButton(icon, description, onClick, Modifier.trimTarget(), enabled)
}

// ---------------------------------------------------------------------------
// Bottom CTA label
// ---------------------------------------------------------------------------

@Composable
internal fun recurringCtaLabel(cta: RecurringCta, amountSuffix: String?): String = when (cta) {
    is RecurringCta.Missing -> stringResource(
        when (cta.reason) {
            RecurringCtaMissing.LOADING -> R.string.recurring_form_cta_loading
            RecurringCtaMissing.ENTER_AMOUNT -> R.string.recurring_form_cta_enter_amount
            RecurringCtaMissing.CHOOSE_ACCOUNT -> R.string.recurring_form_cta_choose_account
            RecurringCtaMissing.ENTER_NAME -> R.string.recurring_form_cta_enter_name
            RecurringCtaMissing.CHOOSE_CATEGORY -> R.string.recurring_form_cta_choose_category
            RecurringCtaMissing.FIX_ERRORS -> R.string.recurring_form_cta_fix_errors
        },
    )
    is RecurringCta.Ready -> stringResource(
        when {
            cta.isEdit -> R.string.recurring_form_cta_save
            cta.kind == TransactionKind.INCOME -> R.string.recurring_form_cta_add_income
            else -> R.string.recurring_form_cta_add_expense
        },
    ) + (amountSuffix?.let { " · $it" } ?: "")
}

// ---------------------------------------------------------------------------
// Date picker (date only)
// ---------------------------------------------------------------------------

@Composable
internal fun FormDateSheet(
    title: String,
    initial: LocalDate,
    maxDate: LocalDate,
    onDismiss: () -> Unit,
    onPicked: (LocalDate) -> Unit,
) {
    DateSheet(
        title = title,
        date = initial,
        maxDate = maxDate,
        onConfirm = {
            onPicked(it)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}
