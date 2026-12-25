package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.operations.CalculatorToggle
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.rememberAmountCalculator
import com.yehor.finora.ui.split.BillPartsText
import com.yehor.finora.ui.split.FractionRow
import com.yehor.finora.ui.split.ShareEdit
import com.yehor.finora.ui.split.ShareRow
import com.yehor.finora.ui.split.SplitSheetState
import com.yehor.finora.ui.split.fractionGlyph

/*
 * The sheet that divides a bill, between people or between accounts. It is `BillPartsContent` in pieces: a scene has to
 * mark what is inside, and the real keypad would take the phone's Back button for the drawn sheet.
 */

/** The pill "½" of [BillKeys]. */
internal const val BILL_HALF_ANCHOR = "bill:half"

/**
 * One part of the bill in [state]: [part] is one of its people or accounts, or null for the first row, which is [first] or
 * me. With a [balance] the row says what is left of it.
 */
@Composable
internal fun BillRow(state: SplitSheetState, text: BillPartsText, part: Account?, first: Account? = null, balance: Money? = null) {
    val split = state.resolve(RateTable.EMPTY)
    val share = split.people.find { it.accountId == part?.id }
    val amount = share?.share ?: split.mine
    val ticked = state.isTicked(part?.id)
    ShareRow(
        account = part ?: first,
        text = text,
        // The app counts the same way: the only equal part gets what the others leave.
        isRest = split.people.count { it.rule == ShareRule.Equal } + (if (split.myRule == ShareRule.Equal) 1 else 0) == 1,
        ticked = ticked,
        rule = if (part == null) split.myRule else state.ruleOf(part.id),
        share = share,
        amount = amount,
        stale = false,
        left = if (ticked && balance != null) balance - amount else null,
        edited = state.edit != null && state.edit?.accountId == part?.id,
        onToggle = {},
        onEdit = {},
    )
}

/** Under the parts: a [label] and an amount. */
@Composable
internal fun BillFooter(label: String, amount: Money) {
    Row(
        Modifier.fillMaxWidth().padding(start = FinoraSpacing.xs, end = FinoraSpacing.xs, top = FinoraSpacing.md, bottom = FinoraSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountText(amount.format(), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
    }
}

/** The keypad half of the sheet while one part is typed: its [caption], the amount, the fractions and the keys. */
@Composable
internal fun GuideScene.BillKeys(state: SplitSheetState, edit: ShareEdit, caption: String) {
    val text = state.editText(RateTable.EMPTY)
    Column(Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(caption, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(FinoraSize.touch))
            Box(Modifier.weight(1f), Alignment.Center) {
                EditorAmount("", text, Eur.symbol, sampleSymbols(), isError = false, MaterialTheme.typography.headlineLarge.fontSize)
            }
            CalculatorToggle(rememberAmountCalculator(), text, {})
        }
        Box {
            FractionRow(state, edit, Eur, onRule = {}, extra = null)
            // Its pills cannot be marked: the same two, unseen, say where the half is in any language.
            Row(Modifier.alpha(0f), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                FilterPill(stringResource(R.string.split_equal), active = false, onClick = {})
                FilterPill(fractionGlyph(2), active = false, onClick = {}, modifier = Modifier.anchor(BILL_HALF_ANCHOR))
            }
        }
        SceneKeypad()
    }
}
