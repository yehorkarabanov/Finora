package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconKeys
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.accounts.AccountFormState
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.accounts.AccountTypeGrid
import com.yehor.finora.ui.accounts.NameGroup
import com.yehor.finora.ui.accounts.OpeningGroup
import com.yehor.finora.ui.accounts.TotalTypesContent
import com.yehor.finora.ui.accounts.TypeTotal
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormScreen
import com.yehor.finora.ui.common.IconPicker
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait

private const val TYPES = "types"
private const val BALANCE = "balance"
private const val CREATE = "create"
private const val INVESTMENTS = "investments"
private const val BY_DEFAULT = "by default"

private const val STEP_PLACES = 0
private const val STEP_BALANCE = 1
private const val STEP_COUNTS = 2
private const val STEP_TOTAL = 3

/** The form's types stand in three columns and two rows. */
private const val TYPE_COLUMNS = 3
private const val TYPE_ROWS = 2

/** A tap on [type] in the form's grid. */
private fun tapType(type: AccountType): Beat {
    val column = type.ordinal % TYPE_COLUMNS
    val row = type.ordinal / TYPE_COLUMNS
    return Beat.Tap(TYPES, (column + 0.5f) / TYPE_COLUMNS, (row + 0.5f) / TYPE_ROWS)
}

/** An account for each place, what to put into its balance, how the balance goes on, and what the total counts. */
internal val AccountsChapter = GuideChapter(
    topic = GuideTopic.ACCOUNTS,
    title = R.string.guide_accounts_title,
    summary = R.string.guide_accounts_summary,
    icon = AppIcons.Account,
    steps = listOf(
        GuideStep(
            R.string.guide_accounts_1_title,
            R.string.guide_accounts_1_text,
            beats = listOf(wait(1_600), wait(500), tapType(AccountType.CASH), wait(1_200), wait(700), tapType(AccountType.SAVINGS)),
        ),
        GuideStep(
            R.string.guide_accounts_2_title,
            R.string.guide_accounts_2_text,
            labels = listOf(R.string.account_form_initial_balance),
            beats = listOf(tap(BALANCE), wait(1_200), tap(CREATE), wait(900)),
        ),
        GuideStep(
            R.string.guide_accounts_3_title,
            R.string.guide_accounts_3_text,
            beats = listOf(wait(1_100), wait(2_000), wait(2_000)),
        ),
        GuideStep(
            R.string.guide_accounts_4_title,
            R.string.guide_accounts_4_text,
            // The amount itself is the button: the left part of the header.
            beats = listOf(Beat.Tap(ACCOUNTS_TOTAL_ANCHOR, x = 0.25f), tap(INVESTMENTS), wait(900), tap(BY_DEFAULT), wait(900)),
        ),
    ),
    action = GuideAction.ADD_ACCOUNT,
    picture = { AccountsPicture() },
)

@Composable
private fun GuideScene.AccountsPicture() {
    val accounts = sampleAccounts()
    val broker = sampleAccount(8, stringResource(R.string.guide_sample_broker), AccountType.INVESTMENT, "investments", 0xFF9C3FE0)
    if (reached(STEP_TOTAL)) {
        AccountsWithTotal(accounts, broker)
    } else {
        AccountsAtWork(accounts)
    }
    Over(!reached(STEP_BALANCE, 3)) { NewAccountForm(accounts) }
    SceneSheet(open = during(STEP_TOTAL, 1) && !reached(STEP_TOTAL, 4)) { WhatCounts() }
}

/** The form for three accounts in turn; the last one goes on to its balance. */
@Composable
private fun GuideScene.NewAccountForm(accounts: SampleAccounts) {
    val shown = when {
        reached(STEP_PLACES, 4) -> accounts.savings
        reached(STEP_PLACES, 1) -> accounts.cash
        else -> accounts.card
    }
    // The type is picked after the name: until then the form keeps the one before.
    val type = when {
        reached(STEP_PLACES, 6) -> AccountType.SAVINGS
        reached(STEP_PLACES, 3) -> AccountType.CASH
        else -> AccountType.BANK
    }
    val name = if (step == STEP_PLACES) typed(shown.name, started = true) else shown.name
    // The type doesn't choose an icon: that is set below, once the form gets to its last account.
    val icon = shown.takeIf { reached(STEP_BALANCE) }
    val state = AccountFormState(
        loaded = true,
        name = name,
        type = type,
        currency = Eur,
        icon = icon?.icon,
        color = icon?.color,
        amountText = typed(SAVED_UP, started = reached(STEP_BALANCE, 1)),
    )
    FormScreen(
        title = stringResource(R.string.account_form_new_title),
        onBack = {},
        bottomBar = {
            FormCtaBar(
                stringResource(if (name.isEmpty()) R.string.account_form_blocker_name else R.string.account_form_cta_create),
                enabled = name.isNotEmpty(),
                onClick = {},
                modifier = Modifier.anchor(CREATE),
            )
        },
    ) {
        NameGroup(state, nameError = null, onName = {}, onCurrencyClick = {})
        SectionHeader(stringResource(R.string.account_form_type), Modifier.padding(top = FinoraSpacing.sm))
        AccountTypeGrid(type, {}, Modifier.anchor(TYPES))
        SectionHeader(stringResource(R.string.account_form_initial_balance), Modifier.padding(top = FinoraSpacing.sm))
        Box(Modifier.anchor(BALANCE)) {
            OpeningGroup(state, enabled = true, errors = emptySet(), dateTooLate = false, onAmount = {}, onDateClick = {})
        }
        SectionHeader(
            stringResource(R.string.picker_icon) + " · " + stringResource(R.string.picker_color),
            Modifier.padding(top = FinoraSpacing.sm),
        )
        GroupedCard(Modifier.fillMaxWidth()) {
            IconPicker(IconKeys.accountGroups, state.icon, state.color, ColorPalette.ACCOUNT_DEFAULT, {})
        }
    }
}

/** What is typed as the balance of the savings account. */
private const val SAVED_UP = "3200"

/** The new account among the others, then an expense, an income and a difference: each changes a balance and the total. */
@Composable
private fun GuideScene.AccountsAtWork(accounts: SampleAccounts) {
    val spent = reached(STEP_COUNTS, 1)
    val earned = reached(STEP_COUNTS, 2)
    val corrected = reached(STEP_COUNTS, 3)
    AccountsTab(
        own = listOf(
            accounts.card to if (earned) "2998" else if (spent) "1198" else "1240",
            accounts.cash to if (corrected) "55" else "60",
            accounts.savings to SAVED_UP,
        ),
        total = if (corrected) "6253" else if (earned) "6258" else if (spent) "4458" else "4500",
        trend = { account, usual ->
            when (account) {
                accounts.card -> usual.after(if (earned) "1758" else if (spent) "-42" else "0")
                accounts.cash -> usual.after(if (corrected) "-5" else "0")
                else -> JustCreated
            }
        },
    ) {
        AccountEntries(
            listOf(
                sampleEntry(3, stringResource(R.string.guide_sample_difference), sampleCategory("other"), accounts.cash, "5", 9, 40) to corrected,
                sampleEntry(2, null, sampleCategory("salary"), accounts.card, "1800", 9, 15) to earned,
                sampleEntry(1, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, "42", 8, 50) to spent,
            ),
        )
    }
}

/** With investments and a debt, which the total leaves out until one of them is ticked. */
@Composable
private fun GuideScene.AccountsWithTotal(accounts: SampleAccounts, broker: Account) {
    val more = reached(STEP_TOTAL, 4)
    AccountsTab(
        own = listOf(accounts.card to "2998", accounts.cash to "55", accounts.savings to SAVED_UP, broker to INVESTED),
        debts = listOf(accounts.vadym to LENT),
        total = if (more) "11253" else "6253",
        counted = if (more) 4 else 3,
        types = typesInUse(investments = more),
        trend = { account, usual ->
            when (account) {
                accounts.card -> usual.after("1758")
                accounts.cash -> usual.after("-5")
                accounts.savings -> JustCreated
                else -> usual
            }
        },
    )
}

/** The month of the savings account: nothing, then its first balance. */
private val JustCreated = AccountTrend(listOf(0, 0, 0, 0, 0, 1), money(SAVED_UP).amountMinor)

/** On the broker account. */
private const val INVESTED = "5000"

/** Owed by the friend. */
private const val LENT = "50"

/** The types of the accounts above, with or without [investments] in the total. */
private fun typesInUse(investments: Boolean): List<TypeTotal> = listOf(
    sampleTypeTotal(AccountType.BANK, "2998", counted = true),
    sampleTypeTotal(AccountType.CASH, "55", counted = true),
    sampleTypeTotal(AccountType.SAVINGS, SAVED_UP, counted = true),
    sampleTypeTotal(AccountType.INVESTMENT, INVESTED, counted = investments),
    sampleTypeTotal(AccountType.DEBT, LENT, counted = false),
)

@Composable
private fun GuideScene.WhatCounts() {
    val ticked = reached(STEP_TOTAL, 2)
    Box {
        Column {
            // It keeps its own ticks, so it starts anew with one more.
            key(ticked) { TotalTypesContent(typesInUse(investments = ticked), {}, {}) }
        }
        // Its rows cannot be marked: these stand where they are. Above "Investments": the title, "All types", three types.
        Spacer(
            Modifier
                .padding(top = FinoraSize.touch + FinoraSize.row * 4)
                .fillMaxWidth()
                .height(FinoraSize.row)
                .anchor(INVESTMENTS),
        )
        Spacer(
            Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = FinoraSpacing.lg)
                .fillMaxWidth(0.5f)
                .height(FinoraSize.button)
                .anchor(BY_DEFAULT),
        )
    }
}
