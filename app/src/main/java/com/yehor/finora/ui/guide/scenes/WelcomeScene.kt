package com.yehor.finora.ui.guide.scenes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.ui.accounts.AccountRow
import com.yehor.finora.ui.accounts.AccountsPicture
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.keys
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.unlessStill
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.EditorMode

/** Steps of the chapter, by what they are about. */
private const val STEP_ACCOUNTS = 0
private const val STEP_EXPENSE = 1
private const val STEP_STATS = 2
private const val STEP_PRIVACY = 3

/** What is typed on the keypad in the second step, after the tap that opens the form. */
private const val AMOUNT = "42"

/** Beats of the second step until the amount is typed. */
private const val TYPED = 1 + AMOUNT.length

/** The lock on the last picture. */
private val LockSize = 104.dp

/** The soft ring around the lock. */
private val LockRing = 156.dp

/** How far below its place a promise on the last picture starts. */
private val PromiseRise = 16.dp

/** The first four things to know: where the money is, what is spent, where it went, and who can see it. */
internal val WelcomeChapter = GuideChapter(
    topic = null,
    title = R.string.guide_welcome_title,
    summary = R.string.guide_welcome_title,
    icon = { AppIcons.Idea },
    steps = listOf(
        GuideStep(R.string.guide_welcome_1_title, R.string.guide_welcome_1_text, beats = listOf(wait(900), wait(1_000), wait(900))),
        GuideStep(
            R.string.guide_welcome_2_title,
            R.string.guide_welcome_2_text,
            beats = listOf(tap(QUICK_EXPENSE_ANCHOR)) + keys(AMOUNT) +
                listOf(tap(EDITOR_NEXT_ANCHOR), tap(EXPENSE_RECENT_ANCHOR), tap(EXPENSE_SAVE_ANCHOR)),
        ),
        GuideStep(
            R.string.guide_welcome_3_title,
            R.string.guide_welcome_3_text,
            beats = listOf(wait(900), tapPeriod(PeriodKind.MONTH), wait(1_200), tapPeriod(PeriodKind.YEAR)),
            mood = NoraMood.ATTENTIVE,
        ),
        GuideStep(
            R.string.guide_welcome_4_title,
            R.string.guide_welcome_4_text,
            beats = listOf(wait(300), wait(600), wait(600), wait(600)),
            mood = NoraMood.HAPPY,
        ),
    ),
    picture = { WelcomePicture() },
)

@Composable
private fun GuideScene.WelcomePicture() {
    val accounts = sampleAccounts()
    val tab = when (step) {
        STEP_ACCOUNTS -> Tab.ACCOUNTS
        STEP_EXPENSE -> Tab.DASHBOARD
        else -> Tab.STATISTICS
    }
    val formOpen = during(STEP_EXPENSE, 1) && !reached(STEP_EXPENSE, TYPED + 3)
    SceneTabs(tab) { shown ->
        when (shown) {
            Tab.ACCOUNTS -> FirstAccounts(accounts)
            Tab.DASHBOARD ->
                HomeTab(sampleRecent(accounts), added = sampleGroceries(accounts, AMOUNT), addedShown = reached(STEP_EXPENSE, TYPED + 3))
            else -> WhereItWent()
        }
    }
    Over(formOpen) {
        AmountStage(EditorMode.EXPENSE, typedKeys(AMOUNT, STEP_EXPENSE, after = 1), accounts.card)
    }
    SceneSheet(open = formOpen && reached(STEP_EXPENSE, TYPED + 1), title = stringResource(R.string.editor_details)) {
        ExpenseDetails(accounts.card, after = "1198", sampleRecentCategories().first().takeIf { reached(STEP_EXPENSE, TYPED + 2) })
    }
    Over(reached(STEP_PRIVACY)) { OnlyYours() }
}

/** The Accounts tab of someone who has just begun: an account at a time, the total growing with them. */
@Composable
private fun GuideScene.FirstAccounts(accounts: SampleAccounts) {
    val all = listOf(accounts.card to CARD_BALANCE, accounts.cash to CASH_BALANCE, accounts.savings to SAVINGS_BALANCE)
    val count = beatsOver(STEP_ACCOUNTS).coerceAtMost(all.lastIndex) + 1
    val total = listOf(CARD_BALANCE, "1300", "4500")[count - 1]
    TabScreen(Tab.ACCOUNTS, actions = { AccountsActions() }, fab = stringResource(R.string.fab_account)) {
        Column {
            SampleTotal(total, counted = count, all = count, parts = all.take(count))
            val arrived = all.indices.map { animateFloatAsState(if (it < count) 1f else 0f, unlessStill(FinoraMotion.fade()), label = "firstAccount") }
            AccountsPicture(
                all.take(count).map { (account, balance) -> account.with(balance) },
                SampleTrends::get,
                mark = { account ->
                    val shown = arrived[all.indexOfFirst { it.first.id == account.id }]
                    Modifier.graphicsLayer { alpha = shown.value }
                },
            ) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    all.forEachIndexed { index, (account, balance) ->
                        Appear(index < count) { FirstAccount(account, balance, index) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstAccount(account: Account, balance: String, index: Int) {
    Column {
        if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
        AccountRow(account.with(balance), SampleTrends[index], {}, null)
    }
}

/** Stats with a week, then a month, then a year of spending; the bar and the shares form anew each time. */
@Composable
private fun GuideScene.WhereItWent() {
    val period = when {
        reached(STEP_STATS, 4) -> YearSpending
        // With the entry of the step before in it.
        reached(STEP_STATS, 2) -> MonthSpending.plus("food", AMOUNT)
        else -> WeekSpending
    }
    StatisticsTab {
        SamplePeriod(period)
        SampleSpendingByCategory(period)
    }
}

/** No screen of the app: a lock, and what Finora does without, one after another. */
@Composable
private fun GuideScene.OnlyYours() {
    val mint = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxSize().padding(horizontal = FinoraSpacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.huge, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.size(LockRing).background(mint.copy(alpha = FinoraAlpha.SUBTLE), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            RoundIcon(AppIcons.Lock, mint, size = LockSize)
        }
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            listOf(R.string.guide_sample_no_signup, R.string.guide_sample_no_ads, R.string.guide_sample_no_servers)
                .forEachIndexed { index, promise -> Promise(stringResource(promise), shown = reached(STEP_PRIVACY, index + 1)) }
        }
    }
}

/** A line that rises into the place kept for it, so nothing around it moves. */
@Composable
private fun GuideScene.Promise(text: String, shown: Boolean) {
    val arrived by animateFloatAsState(if (shown) 1f else 0f, unlessStill(FinoraMotion.fade()), label = "promise")
    GroupedCard(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = arrived
            translationY = (1f - arrived) * PromiseRise.toPx()
        },
    ) {
        ListRow(icon = { RoundIcon(AppIcons.Check, MaterialTheme.colorScheme.primary) }, title = text, subtitle = null, trailing = {})
    }
}
