package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountSearchColumn
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.key
import com.yehor.finora.ui.guide.stage.keys
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.EditorTopBar
import com.yehor.finora.ui.operations.KeypadScreen
import com.yehor.finora.ui.operations.QuickAmountRow
import com.yehor.finora.ui.operations.TransferAmount
import com.yehor.finora.ui.operations.TransferEditUiState
import com.yehor.finora.ui.operations.TransferFormActions
import com.yehor.finora.ui.operations.TransferFormLogic
import com.yehor.finora.ui.operations.TransferTarget
import com.yehor.finora.ui.operations.rememberAmountCalculator
import com.yehor.finora.ui.operations.rememberAmountCaret
import com.yehor.finora.ui.operations.trimRate

private const val CARD_IN_LIST = "card in list"
private const val RECEIVED_NEXT = "received:next"

private const val STEP_STILL_YOURS = 0
private const val STEP_SIDES = 1
private const val STEP_CURRENCIES = 2
private const val STEP_FEE = 3

/** What arrives on the dollar card, typed key by key. */
private const val DOLLARS = "234"

/** What the received amount of a transfer of 75 says while it is corrected: its last digit goes, another one comes. */
private val FeeTyping = listOf("75", "7", "73")

/** Money that stays mine: what a transfer does, which way it goes, and when what arrives is not what left. */
internal val TransferChapter = GuideChapter(
    topic = GuideTopic.TRANSFER,
    title = R.string.guide_transfer_title,
    summary = R.string.guide_transfer_summary,
    icon = AppIcons.Transfer,
    steps = listOf(
        GuideStep(
            R.string.guide_transfer_1_title,
            R.string.guide_transfer_1_text,
            beats = listOf(wait(1_200), wait(2_200)),
            // It is what doesn't change.
            spot = ACCOUNTS_TOTAL_ANCHOR,
        ),
        GuideStep(
            R.string.guide_transfer_2_title,
            R.string.guide_transfer_2_text,
            beats = listOf(tap(TRANSFER_TO_ANCHOR), tap(CARD_IN_LIST), wait(900), tap(TRANSFER_SWAP_ANCHOR), wait(700)),
        ),
        GuideStep(
            R.string.guide_transfer_3_title,
            R.string.guide_transfer_3_text,
            beats = listOf(tap(TRANSFER_RECEIVED_ANCHOR)) + keys(DOLLARS) + tap(RECEIVED_NEXT) + wait(900),
        ),
        GuideStep(
            R.string.guide_transfer_4_title,
            R.string.guide_transfer_4_text,
            labels = listOf(R.string.editor_different_amount),
            beats = listOf(tap(TRANSFER_DIFFERENT_ANCHOR), key('⌫'), key('3'), tap(RECEIVED_NEXT), wait(900)),
        ),
    ),
    action = GuideAction.ADD_TRANSFER,
    picture = { TransferPicture() },
)

@Composable
private fun GuideScene.TransferPicture() {
    val accounts = sampleAccounts()
    AccountsBetween(accounts)
    Over(reached(STEP_SIDES)) {
        when (step) {
            STEP_CURRENCIES -> ToDollars(accounts)
            STEP_FEE -> WithFee(accounts)
            else -> BothSides(accounts)
        }
    }
    SceneSheet(open = during(STEP_SIDES, 1) && !reached(STEP_SIDES, 2)) { AccountList(accounts) }
    Over(during(STEP_CURRENCIES, 1) && !reached(STEP_CURRENCIES, DOLLARS.length + 2)) {
        ReceivedStage(accounts.card, accounts.dollars, "200", DOLLARS.take((beat - 1).coerceIn(0, DOLLARS.length)))
    }
    Over(during(STEP_FEE, 1) && !reached(STEP_FEE, FeeTyping.size + 1)) {
        ReceivedStage(accounts.card, accounts.savings, "75", FeeTyping[(beat - 1).coerceIn(FeeTyping.indices)])
    }
}

/** Cash is taken out, then something is put aside: two balances change each time, the total never does. */
@Composable
private fun GuideScene.AccountsBetween(accounts: SampleAccounts) {
    val withdrawn = reached(STEP_STILL_YOURS, 1)
    val putAside = reached(STEP_STILL_YOURS, 2)
    AccountsTab(
        own = listOf(
            accounts.card to if (putAside) "940" else if (withdrawn) "1140" else "1240",
            accounts.cash to if (withdrawn) "160" else "60",
            accounts.savings to if (putAside) "3400" else "3200",
        ),
        total = "4500",
        trend = { account, usual ->
            when (account) {
                accounts.card -> usual.after(if (putAside) "-300" else if (withdrawn) "-100" else "0")
                accounts.cash -> usual.after(if (withdrawn) "100" else "0")
                else -> usual.after(if (putAside) "200" else "0")
            }
        },
    ) {
        AccountEntries(
            listOf(
                sampleTransfer(2, accounts.card, accounts.savings, "200", hour = 9, minute = 30) to putAside,
                sampleTransfer(1, accounts.card, accounts.cash, "100", hour = 9, minute = 10) to withdrawn,
            ),
        )
    }
}

/** Taking out cash, first from the wrong side. */
@Composable
private fun GuideScene.BothSides(accounts: SampleAccounts) {
    val picked = reached(STEP_SIDES, 2)
    val swapped = reached(STEP_SIDES, 4)
    TransferDetailsStage(
        sent = "100",
        from = if (swapped) accounts.card else accounts.cash,
        to = if (swapped) accounts.cash else accounts.card.takeIf { picked },
        category = sampleCategory("own_account_transfer"),
        differentAmount = picked,
    )
}

@Composable
private fun GuideScene.ToDollars(accounts: SampleAccounts) {
    val entered = reached(STEP_CURRENCIES, DOLLARS.length + 2)
    val rate = TransferFormLogic.effectiveRate("200", DOLLARS, Eur, Usd)?.let { "${it.forward} · ${it.inverse}" }.orEmpty()
    TransferDetailsStage(
        sent = "200",
        from = accounts.card,
        to = accounts.dollars,
        category = sampleCategory("currency_exchange"),
        received = if (entered) DOLLARS else "",
        rate = if (entered) trimRate(rate, sampleSymbols()) else stringResource(R.string.transfer_form_enter_received, Usd.code),
    )
}

@Composable
private fun GuideScene.WithFee(accounts: SampleAccounts) {
    TransferDetailsStage(
        sent = "75",
        from = accounts.card,
        to = accounts.savings,
        category = sampleCategory("savings_transfer"),
        received = FeeTyping.last().takeIf { reached(STEP_FEE, FeeTyping.size + 1) },
        differentAmount = true,
    )
}

/** The sheet of the "To" row. */
@Composable
private fun GuideScene.AccountList(accounts: SampleAccounts) {
    val all = listOf(accounts.card, accounts.cash, accounts.savings, accounts.vadym)
    AccountSearchColumn(
        accounts = all.map { PickableAccount(it, isArchivedOriginal = false) },
        data = AccountPickerData(),
        selectedId = null,
        newDebt = NewDebtOption(Eur) { _, _ -> },
    ) { item, subtitle ->
        val account = item.account
        ListRow(
            icon = { IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT) },
            title = account.name,
            subtitle = subtitle,
            trailing = {},
            modifier = if (account == accounts.card) Modifier.anchor(CARD_IN_LIST) else Modifier,
        )
    }
}

/** The keypad for what arrives [to] when [sent] leaves [from]. */
@Composable
private fun GuideScene.ReceivedStage(from: Account, to: Account, sent: String, received: String) {
    val state = TransferEditUiState(
        allAccounts = listOf(from, to),
        sourceAccountId = from.id,
        destAccountId = to.id,
        sentText = sent,
        receivedText = received,
        receivedLinked = false,
        balances = mapOf(from.id to money("1240"), to.id to if (to.currency == Eur) money("3200") else money("310", to.currency)),
    )
    val caret = rememberAmountCaret(received)
    val calculator = rememberAmountCalculator()
    Box {
        KeypadScreen(
            topBar = { EditorTopBar(EditorMode.TRANSFER, isEdit = false, {}, {}, null, {}) },
            amount = { layout -> TransferAmount(state, TransferTarget.RECEIVED, {}, layout, caret, calculator, TransferFormActions(), {}) },
            keypad = {
                QuickAmountRow(received, to.currency.symbol, {}, trailing = { CalculatorButton() })
                SceneKeypad()
            },
            ctaLabel = stringResource(R.string.editor_next),
            ctaEnabled = true,
            onCta = {},
        )
        // The button cannot be marked: this stands where it is.
        Spacer(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = FinoraSpacing.xl)
                .padding(bottom = FinoraSpacing.lg)
                .fillMaxWidth()
                .height(FinoraSize.button)
                .anchor(RECEIVED_NEXT),
        )
    }
}
