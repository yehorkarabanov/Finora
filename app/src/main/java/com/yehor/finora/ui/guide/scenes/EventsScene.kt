package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.common.TransactionRow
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

/**
 * A New Year party: the event, its purchases, the split, the help of an AI and the result for the chat.
 *
 * The sums, for me and three friends. I paid 300 for the groceries, 75 each. Vadym paid 120 for the pizza, 30 each: he owes
 * me 75 − 30 = 45, Anna and Denys owe me 75 and him 30. From the AI on nobody counts Anna for the pizza, 40 each: Vadym
 * owes me 35, Denys owes him 40. The numbers are in [EventShares].
 *
 * Belongs to pull request #120 (`feat/shared-events`). When it merges:
 * - replace every `guide_soon_*` label in this file and in SampleEvent.kt with the app's own (the end of strings_guide.xml
 *   says which) and delete them;
 * - SampleEvent.kt draws the event's screens; its own comment says which of the app's to use instead;
 * - give the chapter its icon `AppIcons.Event`, and an action that opens the events (a new `GuideAction`);
 * - check that a purchase of mine still counts as my spending until the split, and that the split page still starts with
 *   everybody in equal parts and shows who owes whom at its end.
 */
internal val EventsChapter = GuideChapter(
    topic = GuideTopic.EVENTS,
    title = R.string.guide_events_title,
    summary = R.string.guide_events_summary,
    icon = AppIcons.Calendar,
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
        GuideStep(R.string.guide_events_3_title, R.string.guide_events_3_text, beats = listOf(tap(EVENT_SPLIT_ANCHOR), wait(2_000))),
        GuideStep(
            R.string.guide_events_4_title,
            R.string.guide_events_4_text,
            beats = listOf(tap(EVENT_AI_ANCHOR), wait(1_700), tap(EVENT_COPY_ANCHOR), wait(700), wait(2_600), tap(EVENT_PASTE_ANCHOR)),
        ),
        GuideStep(
            R.string.guide_events_5_title,
            R.string.guide_events_5_text,
            beats = listOf(wait(1_500), tap(EVENT_SHARE_ANCHOR), wait(900)),
            mood = NoraMood.HAPPY,
        ),
    ),
    picture = { EventsPicture() },
)

@Composable
private fun GuideScene.EventsPicture() {
    val accounts = sampleAccounts()
    val theirsAdded = reached(STEP_PURCHASES, 5)
    EventPage(
        accounts,
        groceries = reached(STEP_PURCHASES, 1),
        pizza = theirsAdded,
        split = EventShares.WITHOUT_ANNA.takeIf { step == STEP_RESULT },
        toEnd = during(STEP_RESULT, 1),
        // Later it would lie on the last purchase; in the app it gets out of the way while the page scrolls.
        addShown = !theirsAdded,
        dialOpen = step == STEP_PURCHASES && beat == 2,
    )
    Over(step == STEP_NEW && !reached(STEP_NEW, 6)) { NewEventForm(chosenPeople(accounts)) }
    SceneSheet(open = during(STEP_NEW, 1) && !reached(STEP_NEW, 5), title = stringResource(R.string.guide_soon_event_people)) {
        PeopleChoice(accounts, chosen = chosenPeople(accounts))
    }
    Over(during(STEP_PURCHASES, 3) && !theirsAdded) { TheirPurchaseForm(accounts) }
    // What the two purchases did to my accounts: only the groceries are there.
    Over(during(STEP_PURCHASES, 6)) {
        AccountsTab(
            listOf(accounts.card to "940", accounts.cash to "60"),
            total = "1000",
            trend = { account, usual -> if (account == accounts.card) AfterGroceries else usual },
        ) {
            Column {
                SectionHeader(stringResource(R.string.nav_transactions))
                GroupedCard(Modifier.fillMaxWidth()) {
                    TransactionRow(
                        sampleEntry(1, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, "300", hour = 17),
                        {},
                    )
                }
            }
        }
    }
    val answered = reached(STEP_AI, 6)
    Over(during(STEP_SPLIT, 1) || step == STEP_AI) {
        SplitPage(accounts, if (answered) EventShares.WITHOUT_ANNA else EventShares.EQUAL, answered, toEnd = during(STEP_SPLIT, 2))
    }
    SceneSheet(open = during(STEP_AI, 1) && !answered, title = stringResource(R.string.guide_soon_event_split_ai)) {
        AiSteps(accounts, copied = reached(STEP_AI, 3))
    }
    Over(step == STEP_AI && beat == 4) { AiChat(accounts) }
    Over(during(STEP_RESULT, 2)) {
        Chat(
            stringResource(R.string.guide_sample_event),
            AppIcons.People,
            listOf(
                ChatMessage(stringResource(R.string.guide_sample_chat_question), mine = false),
                ChatMessage(owedMessage(accounts, EventShares.WITHOUT_ANNA), mine = true, shown = reached(STEP_RESULT, 3)),
            ),
        )
    }
}

/** My accounts this month: the groceries came last. */
private val AfterGroceries = AccountTrend(listOf(30, 31, 30, 32, 31, 23), -31_000)

/** Who is ticked at the first step's beat. */
private fun GuideScene.chosenPeople(accounts: SampleAccounts) =
    listOf(accounts.vadym, accounts.anna, accounts.denys).filterIndexed { index, _ -> reached(STEP_NEW, index + 2) }
