package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.accounts.AccountRow
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab

private const val PEOPLE = "people"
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
    icon = AppIcons.People,
    steps = listOf(
        GuideStep(R.string.guide_debts_1_title, R.string.guide_debts_1_text, spot = PEOPLE),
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
        GuideStep(R.string.guide_debts_4_title, R.string.guide_debts_4_text, beats = listOf(wait(900), wait(1_200))),
        GuideStep(R.string.guide_debts_5_title, R.string.guide_debts_5_text, beats = listOf(wait(900), wait(1_200))),
    ),
    action = GuideAction.ADD_TRANSFER,
    picture = { DebtsPicture() },
)

@Composable
private fun GuideScene.DebtsPicture() {
    val accounts = sampleAccounts()
    AccountsWithPeople(accounts)
    Over(during(STEP_LENT) && !reached(STEP_LENT, 4)) { LendingForm(accounts) }
    SceneSheet(open = during(STEP_LENT, 1) && !reached(STEP_LENT, 3), title = stringResource(R.string.transfer_form_to)) {
        PersonSearch(accounts)
    }
}

/** The Accounts tab: my money above, people below. Which people are there depends on the step's story. */
@Composable
private fun GuideScene.AccountsWithPeople(accounts: SampleAccounts) {
    TabScreen(Tab.ACCOUNTS) {
        Column {
            SectionHeader(stringResource(R.string.account_group_accounts))
            GroupedCard(Modifier.fillMaxWidth()) {
                val card = when {
                    during(STEP_LENT, 4) -> "1190"
                    during(STEP_RETURNED, 1) -> "1240"
                    during(STEP_RETURNED) -> "1190"
                    else -> "1240"
                }
                AccountRow(accounts.card.with(card), AccountTrend(listOf(30, 34, 31, 38, 36, 42), 12_000), {}, null)
                AccountRow(accounts.cash.with("60"), AccountTrend(listOf(12, 11, 13, 9, 8, 6), -4_000), {}, null)
            }
        }
        Column {
            SectionHeader(stringResource(R.string.account_group_debts))
            GroupedCard(Modifier.fillMaxWidth().anchor(PEOPLE)) { People(accounts) }
        }
        Entry(accounts)
    }
}

@Composable
private fun GuideScene.People(accounts: SampleAccounts) {
    when (step) {
        STEP_LENT -> Appear(reached(STEP_LENT, 4)) { DebtRow(accounts.vadym, "50") }
        STEP_RETURNED -> DebtRow(accounts.vadym, if (reached(STEP_RETURNED, 1)) "0" else "50")
        STEP_PAID_FOR_ME -> DebtRow(accounts.anna, if (reached(STEP_PAID_FOR_ME, 1)) "-12" else "0")
        else -> {
            DebtRow(accounts.vadym, "50")
            DebtRow(accounts.anna, "-12")
            // Paid back while the reader watches: at zero it folds away.
            Appear(step == STEP_SIGNS && !reached(STEP_SIGNS, 2)) {
                DebtRow(accounts.denys, if (reached(STEP_SIGNS, 1)) "0" else "20")
            }
            Appear(reached(STEP_SIGNS, 2)) { SettledRow() }
        }
    }
}

@Composable
private fun DebtRow(person: Account, balance: String) = AccountRow(person.with(balance), trend = null, onOpen = {}, onRestore = null)

/** The fold of people I'm even with, closed. */
@Composable
private fun SettledRow() {
    ListRow(
        icon = { RoundIcon(AppIcons.Check, MaterialTheme.colorScheme.onSurfaceVariant) },
        title = stringResource(R.string.accounts_settled),
        subtitle = null,
        trailing = {},
    )
}

/** What the step's story writes into History. */
@Composable
private fun GuideScene.Entry(accounts: SampleAccounts) {
    val entry = when (step) {
        STEP_LENT -> sampleTransfer(1, accounts.card, accounts.vadym, "50", hour = 14).takeIf { reached(STEP_LENT, 4) }
        STEP_RETURNED -> sampleTransfer(2, accounts.vadym, accounts.card, "50", hour = 19).takeIf { reached(STEP_RETURNED, 1) }
        STEP_PAID_FOR_ME ->
            sampleEntry(3, stringResource(R.string.guide_sample_ticket), sampleCategory("entertainment"), accounts.anna, "12", hour = 20)
                .takeIf { reached(STEP_PAID_FOR_ME, 1) }
        else -> null
    }
    Appear(entry != null) {
        Column {
            SectionHeader(stringResource(R.string.nav_transactions))
            GroupedCard(Modifier.fillMaxWidth()) { if (entry != null) TransactionRow(entry, {}) }
        }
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

/** The account picker while a new name is typed: the last row offers to add the person. */
@Composable
private fun GuideScene.PersonSearch(accounts: SampleAccounts) {
    val name = typed(accounts.vadym.name, started = during(STEP_LENT, 1))
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        SearchField(name, {}, stringResource(R.string.account_picker_search))
        Box(Modifier.anchor(ADD)) {
            GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                ListRow(
                    icon = { RoundIcon(AppIcons.Add, MaterialTheme.colorScheme.primary) },
                    title = stringResource(R.string.account_picker_add, accounts.vadym.name),
                    subtitle = stringResource(R.string.account_picker_new_debt),
                    trailing = {},
                )
            }
        }
        // Room for the keyboard the real sheet would have here.
        GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            AccountRow(accounts.cash.with("60"), null, {}, null)
            AccountRow(accounts.savings.with("3200"), null, {}, null)
        }
    }
}
