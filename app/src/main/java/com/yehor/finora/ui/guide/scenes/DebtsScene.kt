package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.common.AddPersonRow
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait

private const val ADD = "add"

private const val STEP_WHAT = 0
private const val STEP_SIGNS = 1
private const val STEP_LENT = 2
private const val STEP_RETURNED = 3
private const val STEP_PAID_FOR_ME = 4

/** What sets a debt apart from an account, and the three things that happen to it. */
internal val DebtsChapter = GuideChapter(
    topic = GuideTopic.DEBTS,
    title = R.string.guide_debts_title,
    summary = R.string.guide_debts_summary,
    icon = { AppIcons.People },
    steps = listOf(
        GuideStep(R.string.guide_debts_1_title, R.string.guide_debts_1_text, spot = ACCOUNTS_DEBTS_ANCHOR),
        GuideStep(
            R.string.guide_debts_2_title,
            R.string.guide_debts_2_text,
            labels = listOf(R.string.accounts_settled),
            beats = listOf(wait(1_800), wait(1_200)),
        ),
        GuideStep(
            R.string.guide_debts_3_title,
            R.string.guide_debts_3_text,
            beats = listOf(tap(TRANSFER_TO_ANCHOR), wait(1_400), tap(ADD), tap(TRANSFER_SAVE_ANCHOR), wait(1_200)),
        ),
        GuideStep(R.string.guide_debts_4_title, R.string.guide_debts_4_text, beats = listOf(wait(1_200), wait(1_800), wait(1_200))),
        GuideStep(R.string.guide_debts_5_title, R.string.guide_debts_5_text, beats = listOf(wait(1_200), wait(1_200))),
    ),
    action = GuideAction.ADD_TRANSFER,
    picture = { DebtsPicture() },
)

@Composable
private fun GuideScene.DebtsPicture() {
    val accounts = sampleAccounts()
    AccountsWithPeople(accounts)
    Over(during(STEP_LENT) && !reached(STEP_LENT, 4)) { LendingForm(accounts) }
    SceneSheet(open = during(STEP_LENT, 1) && !reached(STEP_LENT, 3)) {
        PersonSearch(accounts)
    }
}

/** The Accounts tab: my money above, people below. Which people are there depends on the step's story. */
@Composable
private fun GuideScene.AccountsWithPeople(accounts: SampleAccounts) {
    val lent = during(STEP_LENT, 4) || during(STEP_RETURNED) && !reached(STEP_RETURNED, 1)
    val (debts, settled) = people(accounts)
    AccountsTab(
        own = listOf(accounts.card to if (lent) "1190" else CARD_BALANCE, accounts.cash to CASH_BALANCE),
        debts = debts,
        settled = settled,
        total = if (lent) "1250" else "1300",
        trend = { account, usual -> if (lent && account == accounts.card) usual.after("-50") else usual },
    ) {
        AccountEntries(
            listOf(
                sampleTransfer(1, accounts.card, accounts.vadym, "50", hour = 14) to during(STEP_LENT, 4),
                sampleTransfer(2, accounts.vadym, accounts.card, "50", hour = 19) to during(STEP_RETURNED, 1),
                sampleEntry(3, stringResource(R.string.guide_sample_ticket), sampleCategory("entertainment"), accounts.anna, "12", hour = 20)
                    to during(STEP_PAID_FOR_ME, 1),
            ),
        )
    }
}

/** Who owes what at the scene's moment, and how many debts are settled: at zero a debt folds away after a moment. */
private fun GuideScene.people(accounts: SampleAccounts): Pair<List<Pair<Account, String>>, Int> {
    val vadym = accounts.vadym to "50"
    val anna = accounts.anna to "-12"
    return when (step) {
        STEP_WHAT -> listOf(vadym, anna) to 0
        STEP_SIGNS -> when {
            reached(STEP_SIGNS, 2) -> listOf(vadym, anna) to 1
            else -> listOf(vadym, anna, accounts.denys to if (reached(STEP_SIGNS, 1)) "0" else "20") to 0
        }
        STEP_LENT -> (if (reached(STEP_LENT, 4)) listOf(vadym) else emptyList()) to 0
        STEP_RETURNED -> when {
            reached(STEP_RETURNED, 2) -> emptyList<Pair<Account, String>>() to 1
            else -> listOf(accounts.vadym to if (reached(STEP_RETURNED, 1)) "0" else "50") to 0
        }
        else -> (if (reached(STEP_PAID_FOR_ME, 1)) listOf(vadym, anna) else listOf(vadym)) to 0
    }
}

/** The transfer form's second stage: from my card, to whom is still open. */
@Composable
private fun GuideScene.LendingForm(accounts: SampleAccounts) {
    TransferDetailsStage(
        sent = "50",
        from = accounts.card,
        to = accounts.vadym.takeIf { reached(STEP_LENT, 3) },
        category = sampleCategory("own_account_transfer"),
        toIsNew = true,
    )
}

/** The account picker while a new name is typed: nobody is called that yet, so it offers to add the person. */
@Composable
private fun GuideScene.PersonSearch(accounts: SampleAccounts) {
    val name = typed(accounts.vadym.name, started = during(STEP_LENT, 1))
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        SearchField(name, {}, stringResource(R.string.account_picker_search))
        Box(Modifier.anchor(ADD)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                AddPersonRow(name.ifEmpty { accounts.vadym.name }, NewDebtOption(Eur) { _, _ -> }, emptyList())
            }
        }
    }
}
