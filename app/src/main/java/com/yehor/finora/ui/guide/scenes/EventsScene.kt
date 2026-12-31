package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.events.owedText
import com.yehor.finora.ui.events.text
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait

private const val STEP_NEW = 0
private const val STEP_PURCHASES = 1
private const val STEP_SPLIT = 2
private const val STEP_AI = 3
private const val STEP_RESULT = 4
private const val STEP_SETTLE = 5

/**
 * A New Year party: the event, its purchases, the split, the help of an AI, the result for the chat, and the money that
 * comes back.
 *
 * The sums, for me and three friends. I paid 300 for the groceries, 75 each, and Vadym 120 for the pizza, 30 each. Anna had
 * no pizza, so it is 40 for the others. Denys didn't drink, and drinks were 60 of the groceries: he had 60 of them and
 * everybody else 80. So Vadym owes me 80 − 40 = 40, Anna 80 and Denys 60, and Denys owes Vadym 40. Folded together that is
 * Anna 80 and Denys 100 to me: two payments instead of four. All of it is worked out by the app from [sampleParty].
 */
internal val EventsChapter = GuideChapter(
    topic = GuideTopic.EVENTS,
    title = R.string.guide_events_title,
    summary = R.string.guide_events_summary,
    icon = { AppIcons.Event },
    steps = listOf(
        GuideStep(
            R.string.guide_events_1_title,
            R.string.guide_events_1_text,
            beats = listOf(
                tap(EVENT_PEOPLE_ANCHOR),
                tap(EVENT_VADYM_ANCHOR),
                tap(EVENT_ANNA_ANCHOR),
                tap(EVENT_DENYS_ANCHOR),
                tap(EVENT_PEOPLE_DONE_ANCHOR),
                tap(EVENT_CREATE_ANCHOR),
            ),
        ),
        GuideStep(
            R.string.guide_events_2_title,
            R.string.guide_events_2_text,
            beats = listOf(wait(700), tap(EVENT_FAB_ANCHOR), tap(EVENT_THEIRS_ANCHOR), wait(1_500), tap(EVENT_ADD_PURCHASE_ANCHOR), wait(2_000)),
        ),
        GuideStep(
            R.string.guide_events_3_title,
            R.string.guide_events_3_text,
            labels = listOf(R.string.event_split_title),
            beats = listOf(tap(EVENT_SPLIT_ANCHOR), wait(900), tap(EVENT_ANNA_PILL_ANCHOR), wait(1_200), wait(2_000)),
        ),
        GuideStep(
            R.string.guide_events_4_title,
            R.string.guide_events_4_text,
            beats = listOf(tap(EVENT_AI_ANCHOR), wait(1_700), tap(EVENT_COPY_ANCHOR), wait(700), wait(2_600), tap(EVENT_PASTE_ANCHOR)),
        ),
        GuideStep(
            R.string.guide_events_5_title,
            R.string.guide_events_5_text,
            beats = listOf(wait(1_500), tap(EVENT_SHARE_ANCHOR), wait(900)),
        ),
        GuideStep(
            R.string.guide_events_6_title,
            R.string.guide_events_6_text,
            labels = listOf(R.string.event_fewest, R.string.event_paid_back),
            beats = listOf(wait(1_200), tap(EVENT_FEWEST_ANCHOR), wait(1_500), tap(EVENT_LINE_ANCHOR), wait(900), tap(EVENT_PAID_ANCHOR), wait(1_200)),
            mood = NoraMood.HAPPY,
        ),
    ),
    action = GuideAction.EVENTS,
    picture = { EventsPicture() },
)

@Composable
private fun GuideScene.EventsPicture() {
    val accounts = sampleAccounts()
    val theirsAdded = reached(STEP_PURCHASES, 5)
    val answered = reached(STEP_AI, 6)
    val shares = when {
        answered -> PartyShares.WITHOUT_DRINKS
        reached(STEP_SPLIT, 3) -> PartyShares.WITHOUT_ANNA
        else -> PartyShares.EQUAL
    }
    val event = sampleParty(
        accounts,
        groceries = reached(STEP_PURCHASES, 1),
        pizza = theirsAdded,
        shares = shares,
        stage = when {
            reached(STEP_SETTLE, 6) -> PartyStage.PAID
            reached(STEP_SETTLE, 2) -> PartyStage.FOLDED
            step >= STEP_RESULT -> PartyStage.SPLIT
            else -> PartyStage.COLLECTING
        },
    )
    EventPage(
        event,
        // The switch is lower than the phone reaches; what it leaves is short again.
        toEnd = during(STEP_RESULT, 1) || step == STEP_SETTLE && !reached(STEP_SETTLE, 3),
        // Later it would lie on the last purchase; in the app it gets out of the way while the page scrolls.
        addShown = !theirsAdded,
        dialOpen = step == STEP_PURCHASES && beat == 2,
    )
    Over(step == STEP_NEW && !reached(STEP_NEW, 6)) { NewEventForm(chosenPeople(accounts)) }
    SceneSheet(open = during(STEP_NEW, 1) && !reached(STEP_NEW, 5), title = stringResource(R.string.event_people)) {
        PeopleChoice(accounts, chosen = chosenPeople(accounts))
    }
    Over(during(STEP_PURCHASES, 3) && !theirsAdded) { TheirPurchaseForm(accounts) }
    // What the two purchases did to my accounts: only the groceries are there.
    Over(during(STEP_PURCHASES, 6)) {
        AccountsTab(
            listOf(accounts.card to "940", accounts.cash to CASH_BALANCE),
            total = "1000",
            trend = { account, usual -> if (account == accounts.card) AfterGroceries else usual },
        ) {
            TitledSection(stringResource(R.string.nav_transactions)) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    TransactionRow(
                        sampleEntry(1, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, "300", hour = 17),
                        {},
                    )
                }
            }
        }
    }
    Over(during(STEP_SPLIT, 1) || step == STEP_AI) { SplitPage(event, answered, toEnd = during(STEP_SPLIT, 4)) }
    SceneSheet(open = during(STEP_AI, 1) && !answered, title = stringResource(R.string.event_split_ai)) {
        AiSteps(accounts, copied = reached(STEP_AI, 3))
    }
    Over(step == STEP_AI && beat == 4) { AiChat(accounts) }
    Over(during(STEP_RESULT, 2)) {
        Chat(
            stringResource(R.string.guide_sample_event),
            AppIcons.People,
            listOf(
                ChatMessage(stringResource(R.string.guide_sample_chat_question), mine = false),
                ChatMessage(owedText(event, event.owed()), mine = true, shown = reached(STEP_RESULT, 3)),
            ),
        )
    }
    SceneSheet(open = during(STEP_SETTLE, 4) && !reached(STEP_SETTLE, 6), title = event.denysOwesMe()?.text()) { WhyDenysOwes(event) }
}

/** My accounts this month: the groceries came last. */
private val AfterGroceries = AccountTrend(listOf(30, 31, 30, 32, 31, 23), -31_000)

/** Who is ticked at the first step's beat. */
private fun GuideScene.chosenPeople(accounts: SampleAccounts) =
    listOf(accounts.vadym, accounts.anna, accounts.denys).filterIndexed { index, _ -> reached(STEP_NEW, index + 2) }
