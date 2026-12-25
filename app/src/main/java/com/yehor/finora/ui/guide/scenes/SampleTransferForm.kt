package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.input.SmallPill
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.common.NewAccountBadge
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.operations.AccountShelfRow
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.EditorHeaderRow
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.FORM_MINUS
import com.yehor.finora.ui.operations.ShelfContentInset
import com.yehor.finora.ui.operations.ShelfIcon
import com.yehor.finora.ui.operations.ShelfRow
import com.yehor.finora.ui.operations.ShelfValue

/** Anchors of [TransferDetailsStage]. */
internal const val TRANSFER_FROM_ANCHOR = "transfer:from"
internal const val TRANSFER_TO_ANCHOR = "transfer:to"
internal const val TRANSFER_SWAP_ANCHOR = "transfer:swap"
internal const val TRANSFER_DIFFERENT_ANCHOR = "transfer:different"
internal const val TRANSFER_RECEIVED_ANCHOR = "transfer:received"
internal const val TRANSFER_SAVE_ANCHOR = "transfer:save"

/**
 * The second stage of a new transfer: [sent] on top, then from, to and the category on the sheet, and the save button.
 * [received] adds the "they receive" row, grey while it is empty, with [rate] under it; [differentAmount] offers the
 * pill that adds it.
 */
@Composable
internal fun GuideScene.TransferDetailsStage(
    sent: String,
    from: Account?,
    to: Account?,
    category: Category? = null,
    toIsNew: Boolean = false,
    received: String? = null,
    rate: String? = null,
    differentAmount: Boolean = false,
) {
    val symbols = sampleSymbols()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = FinoraSpacing.lg).padding(top = FinoraSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EditorHeaderRow(
                tabs = listOf(R.string.transaction_kind_expense, R.string.transaction_kind_income, R.string.transaction_kind_transfer)
                    .map { stringResource(it) },
                selected = EditorMode.TRANSFER.ordinal,
                locked = false,
                onSelect = {},
                onClose = {},
                menu = null,
            )
            Push()
            EditorAmount(FORM_MINUS, sent, (from ?: to)?.currency?.symbol ?: Eur.symbol, symbols, isError = false)
            Push()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(FinoraShape.sheetTop)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            Text(
                stringResource(R.string.editor_details),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            GroupedCard(Modifier.fillMaxWidth()) {
                Box(Modifier.anchor(TRANSFER_FROM_ANCHOR)) {
                    AccountShelfRow(stringResource(R.string.transfer_form_from), from, null, symbols, null, false, {})
                }
                FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                Box(Modifier.anchor(TRANSFER_TO_ANCHOR)) {
                    AccountShelfRow(
                        stringResource(R.string.transfer_form_to),
                        to,
                        null,
                        symbols,
                        null,
                        false,
                        {},
                        extraTrailing = {
                            if (toIsNew && to != null) NewAccountBadge()
                            RoundIconButton(AppIcons.SwapVertical, null, {}, Modifier.anchor(TRANSFER_SWAP_ANCHOR))
                        },
                        below = if (differentAmount && received == null) {
                            {
                                Box(Modifier.padding(start = ShelfContentInset)) {
                                    SmallPill(stringResource(R.string.editor_different_amount), {}, Modifier.anchor(TRANSFER_DIFFERENT_ANCHOR))
                                }
                            }
                        } else {
                            null
                        },
                    )
                }
                if (received != null) {
                    FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                    Box(Modifier.anchor(TRANSFER_RECEIVED_ANCHOR)) {
                        ShelfRow(
                            { ShelfIcon(AppIcons.Currency) },
                            stringResource(R.string.editor_they_receive),
                            {},
                            supporting = rate,
                            // Without the "Same amount" pill of a same-currency transfer: in Russian it leaves no room for the amount.
                            trailing = { ShelfValue("+$received ${to?.currency?.symbol.orEmpty()}", muted = received.isEmpty()) },
                        )
                    }
                }
                FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                CategoryShelfRow(
                    CategoryTree(listOfNotNull(category)),
                    CategoryType.TRANSFER,
                    category?.id,
                    showUncategorized = false,
                    showError = false,
                    onClick = {},
                )
            }
            PrimaryButton(stringResource(R.string.editor_save_transfer), {}, Modifier.anchor(TRANSFER_SAVE_ANCHOR), enabled = to != null)
        }
    }
}
