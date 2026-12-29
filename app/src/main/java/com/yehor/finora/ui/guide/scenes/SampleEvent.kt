package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.ScrollableText
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FinoraTextField
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NumberedStep
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.AddFabBottomOffsetDp
import com.yehor.finora.designsystem.component.navigation.AddFabHeightDp
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.EventTransfer
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.PersonShare
import com.yehor.finora.domain.event.PurchasePlan
import com.yehor.finora.domain.event.PurchaseSplit
import com.yehor.finora.domain.event.SettleRoutes
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.fewerTransfers
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.event.resettled
import com.yehor.finora.domain.event.toggled
import com.yehor.finora.domain.event.withFewestTransfers
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.events.EventDetailActions
import com.yehor.finora.ui.events.EventDetailUiState
import com.yehor.finora.ui.events.EventFormFields
import com.yehor.finora.ui.events.EventFormInput
import com.yehor.finora.ui.events.EventFormUiState
import com.yehor.finora.ui.events.EventHero
import com.yehor.finora.ui.events.EventPurchaseActions
import com.yehor.finora.ui.events.EventPurchaseInput
import com.yehor.finora.ui.events.EventPurchaseUiState
import com.yehor.finora.ui.events.EventSplitActions
import com.yehor.finora.ui.events.EventSplitInput
import com.yehor.finora.ui.events.EventSplitSections
import com.yehor.finora.ui.events.EventSplitUiState
import com.yehor.finora.ui.events.OwedActions
import com.yehor.finora.ui.events.OwedModifiers
import com.yehor.finora.ui.events.OwedSection
import com.yehor.finora.ui.events.OwedSheetContent
import com.yehor.finora.ui.events.PaidSection
import com.yehor.finora.ui.events.PurchaseFields
import com.yehor.finora.ui.events.PurchaseGroup
import com.yehor.finora.ui.events.RoutesModifiers
import com.yehor.finora.ui.events.SettleRoutesContent
import com.yehor.finora.ui.events.eventCandidates
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.EditorAmount

/*
 * A party for the drawn phone: a sample `Event`, and the app's own event screens drawn from it. Those scroll by themselves
 * in the app; here [EventScreen] scrolls for the scene.
 */

/** Anchors of [NewEventForm] and [PeopleChoice]. */
internal const val EVENT_PEOPLE_ANCHOR = "event:people"
internal const val EVENT_VADYM_ANCHOR = "event:vadym"
internal const val EVENT_ANNA_ANCHOR = "event:anna"
internal const val EVENT_DENYS_ANCHOR = "event:denys"
internal const val EVENT_PEOPLE_DONE_ANCHOR = "event:peopleDone"
internal const val EVENT_CREATE_ANCHOR = "event:create"

/** Anchors of [EventPage]. */
internal const val EVENT_FAB_ANCHOR = "event:fab"
internal const val EVENT_THEIRS_ANCHOR = "event:theirs"
internal const val EVENT_SPLIT_ANCHOR = "event:split"
internal const val EVENT_SHARE_ANCHOR = "event:share"
internal const val EVENT_ROUTES_ANCHOR = "event:routes"
internal const val EVENT_FEWEST_ANCHOR = "event:fewest"
internal const val EVENT_LINE_ANCHOR = "event:line"

/** Anchors of [TheirPurchaseForm], [SplitPage], [AiSteps], [WhyDenysOwes] and [DenysThroughMe]. */
internal const val EVENT_ADD_PURCHASE_ANCHOR = "event:addPurchase"
internal const val EVENT_ANNA_PILL_ANCHOR = "event:annaPill"
internal const val EVENT_AI_ANCHOR = "event:ai"
internal const val EVENT_COPY_ANCHOR = "event:copy"
internal const val EVENT_PASTE_ANCHOR = "event:paste"
internal const val EVENT_PAID_ANCHOR = "event:paid"
internal const val EVENT_ROUTE_ROW_ANCHOR = "event:routeRow"
internal const val EVENT_ROUTE_PILL_ANCHOR = "event:routePill"
internal const val EVENT_ROUTE_DONE_ANCHOR = "event:routeDone"

private const val GROCERIES_ID = 1L
private const val PIZZA_ID = 2L

/** Who shared what of the party. */
internal enum class PartyShares {
    /** Everybody shares everything. */
    EQUAL,

    /** Anna had no pizza. */
    WITHOUT_ANNA,

    /** Neither did Denys have a drink, and those were 60 of the groceries. */
    WITHOUT_DRINKS,
}

/** How far the party has come. */
internal enum class PartyStage { COLLECTING, SPLIT, FOLDED, PAID }

/** The people of the party as the event has them. */
private fun SampleAccounts.party(): List<EventPerson> = listOf(vadym, anna, denys).map { EventPerson(it.id, it.name, it.color, it) }

/** The party: I paid 300 for the groceries and Vadym 120 for the pizza. */
@Composable
internal fun sampleParty(accounts: SampleAccounts, groceries: Boolean, pizza: Boolean, shares: PartyShares, stage: PartyStage): Event {
    val people = accounts.party()
    val (vadym, anna, denys) = people
    val food = sampleEntry(GROCERIES_ID, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, "300", hour = 17)
    val slices = stringResource(R.string.guide_sample_pizza)
    val restaurants = sampleCategory("restaurants_cafes")
    fun drinksApart(): SplitDraft {
        fun share(amount: String) = ShareRule.exact(amount, food.total)
        return SplitDraft(share("80"), listOf(vadym to "80", anna to "80", denys to "60").map { (person, amount) -> SplitPerson(EventParty.idOf(person), share(amount)) })
    }
    val mine = MyPurchase(GROCERIES_ID, food, onlyMine = false, plan = PurchasePlan(drinksApart()).takeIf { shares == PartyShares.WITHOUT_DRINKS })
    val theirs = TheirPurchase(PIZZA_ID, vadym, money("120"), food.occurredAt + 1, slices, restaurants, split = null, expense = null)
        .let { if (shares == PartyShares.EQUAL) it else it.copy(plan = it.toggled(anna, people)) }
    val event = Event(1, stringResource(R.string.guide_sample_event), code = "", createdAt = 0, people, listOfNotNull(theirs.takeIf { pizza }, mine.takeIf { groceries }))
    if (stage == PartyStage.COLLECTING) return event

    val planned = EventSplitPlanner(people, RateTable.EMPTY).plan(event.purchases).purchases.associate { it.purchase.id to requireNotNull(it.split) }
    val byParty = people.associateBy { EventParty.idOf(it) }
    val split = event.copy(
        purchases = event.purchases.map { purchase ->
            val split = planned.getValue(purchase.id)
            when (purchase) {
                is MyPurchase -> purchase.copy(
                    expense = purchase.expense.copy(
                        split = ExpenseSplit(
                            split.total, split.mine, split.myRule,
                            split.sharing.map { ExpenseShare(requireNotNull(byParty.getValue(it.accountId).account), it.share, it.share, it.rule, rate = null) },
                        ),
                    ),
                )
                is TheirPurchase -> {
                    val me = split.sharing.first { it.accountId == EventParty.ME }
                    val others = split.sharing.filter { it.accountId != EventParty.ME }.map { PersonShare(byParty.getValue(it.accountId), it.share, it.rule) }
                    purchase.copy(
                        split = PurchaseSplit(me.share, me.rule, listOf(PersonShare(vadym, split.mine, ShareRule.Equal)) + others),
                        expense = sampleEntry(3, slices, restaurants, accounts.vadym, me.share.toPlainString()),
                    )
                }
            }
        },
    )
    val folded = if (stage == PartyStage.SPLIT) split else split.withFewestTransfers().first
    if (stage != PartyStage.PAID) return folded
    val due = folded.owed().first { it.from?.id == denys.id && it.isMine }.amount
    return folded.copy(transfers = folded.transfers + EventTransfer(1, denys, null, due, due, food.occurredAt + 2))
}

/** What the people owe me now: only for the party, so it is what the event says. */
private fun Event.debts(): Map<Long, Money> =
    people.mapNotNull { it.account }.associate { account -> account.id to (owed().find { it.isMine && it.person?.account == account }?.amount ?: Money.zero(account.currency)) }

/** The line that is tapped at the end. */
internal fun Event.denysOwesMe(): Owed? = owed().find { it.to == null && it.from == people.last() }

/** A page of an event: its title, the [content], scrolled down when [toEnd], and what stays under it. */
@Composable
private fun GuideScene.EventScreen(
    title: String,
    toEnd: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    bottomRoom: Dp = FinoraSpacing.lg,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState(if (toEnd && still) Int.MAX_VALUE else 0)
    LaunchedEffect(toEnd, still) {
        if (!still) scroll.animateScrollTo(if (toEnd) scroll.maxValue else 0, FinoraMotion.guideCamera())
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopBar(title, {}, actions = actions)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = FinoraSpacing.xl)
                .padding(top = FinoraSpacing.sm, bottom = bottomRoom),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
            content = content,
        )
        bottomBar()
    }
}

/** A new event: its name being typed, and the people [chosen] so far. */
@Composable
internal fun GuideScene.NewEventForm(chosen: List<Account>) {
    EventScreen(
        stringResource(R.string.event_new),
        bottomBar = { FormCtaBar(stringResource(R.string.event_cta_create), enabled = true, {}, Modifier.anchor(EVENT_CREATE_ANCHOR)) },
    ) {
        EventFormFields(
            EventFormUiState(
                loading = false,
                input = EventFormInput(typed(stringResource(R.string.guide_sample_event), started = true), chosen.map { it.id }),
                candidates = eventCandidates(emptyList(), chosen, emptyList(), Eur),
            ),
            {}, {}, {}, {},
            peopleModifier = Modifier.anchor(EVENT_PEOPLE_ANCHOR),
        )
    }
}

/** Who takes part, on a sheet: my three friends, ticked when they are [chosen]. */
@Composable
internal fun GuideScene.PeopleChoice(accounts: SampleAccounts, chosen: List<Account>) {
    SearchField("", {}, stringResource(R.string.account_picker_search))
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        listOf(accounts.vadym to EVENT_VADYM_ANCHOR, accounts.anna to EVENT_ANNA_ANCHOR, accounts.denys to EVENT_DENYS_ANCHOR)
            .forEachIndexed { index, (person, anchor) ->
                if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                SelectableRow(
                    title = person.name,
                    selected = person in chosen,
                    onClick = {},
                    modifier = Modifier.anchor(anchor),
                    icon = { IconBadge(person.icon, person.color, ColorPalette.ACCOUNT_DEFAULT) },
                    subtitle = person.currency.code,
                )
            }
    }
    PrimaryButton(stringResource(R.string.transaction_form_tags_done), {}, Modifier.anchor(EVENT_PEOPLE_DONE_ANCHOR))
}

/** The page of [event] with everything on it so far. [addShown] is the add button and [dialOpen] its three choices. */
@Composable
internal fun GuideScene.EventPage(event: Event, toEnd: Boolean, addShown: Boolean, dialOpen: Boolean) {
    val state = EventDetailUiState(event, balances = event.debts(), fewest = event.fewerTransfers(event.debts()::get))
    EventScreen(
        event.name,
        toEnd = toEnd,
        actions = { RoundActions(AppIcons.Edit, AppIcons.More) },
        bottomRoom = BarRoom,
    ) {
        EventHero(event, state, EventDetailActions(), {}, splitModifier = Modifier.anchor(EVENT_SPLIT_ANCHOR))
        if (event.purchases.isEmpty()) EmptyCard(stringResource(R.string.event_no_purchases), icon = AppIcons.Receipt)
        val (split, open) = event.purchases.partition { it.isSplit }
        if (open.isNotEmpty()) PurchaseGroup(stringResource(R.string.events_open), open, event.people) {}
        val owed = event.owed()
        if (owed.isNotEmpty()) {
            OwedSection(
                event, owed, state, {}, {},
                OwedModifiers(
                    line = { if (it == event.denysOwesMe()) Modifier.anchor(EVENT_LINE_ANCHOR) else Modifier },
                    routes = Modifier.anchor(EVENT_ROUTES_ANCHOR),
                    fewest = Modifier.anchor(EVENT_FEWEST_ANCHOR),
                    share = Modifier.anchor(EVENT_SHARE_ANCHOR),
                ),
            )
        }
        val paid = event.transfers.filterNot { it.isMove }
        if (paid.isNotEmpty()) PaidSection(paid) {}
        if (split.isNotEmpty()) PurchaseGroup(stringResource(R.string.events_done), split, event.people) {}
    }
    TabBar(Tab.DASHBOARD)
    if (addShown) AddPurchase(dialOpen)
}

/** The app's add button on the event's page, and the three ways to add a purchase while it is [open]. */
@Composable
private fun GuideScene.AddPurchase(open: Boolean) {
    val dial = listOf(
        SpeedDialItem(stringResource(R.string.event_add_saved), AppIcons.Receipt) {},
        SpeedDialItem(stringResource(R.string.event_add_theirs), AppIcons.People) {},
        SpeedDialItem(stringResource(R.string.event_add_mine), AppIcons.Expense) {},
    )
    AddFab(FabMode.EXTENDED, open, {}, stringResource(R.string.event_purchase_new), dial, Modifier.underStatusBar())
    // The button itself and the middle row.
    Box(Modifier.fillMaxSize().padding(end = FinoraSpacing.xl, bottom = AddFabBottomOffsetDp.dp), Alignment.BottomEnd) {
        StandIn(EVENT_FAB_ANCHOR, Modifier.size(AddFabHeightDp.dp))
        StandIn(EVENT_THEIRS_ANCHOR, Modifier.padding(bottom = MiddleDialRow).size(FinoraSize.touch))
    }
}

/** How far the middle row of the add button's choices is above the button's foot: the button, one row and two gaps. */
private val MiddleDialRow = 122.dp

/** Somebody else's purchase while it is added: a draft that Vadym paid for. */
@Composable
internal fun GuideScene.TheirPurchaseForm(accounts: SampleAccounts) {
    val symbols = sampleSymbols()
    EventScreen(
        stringResource(R.string.event_purchase_new),
        bottomBar = {
            FormCtaBar(stringResource(R.string.event_cta_add_purchase), enabled = true, {}, Modifier.anchor(EVENT_ADD_PURCHASE_ANCHOR))
        },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            EditorAmount("", "120", Eur.symbol, symbols, isError = false)
            Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                AccountSelectorPill(accounts.vadym, null, symbols, {})
                FilterPill(Eur.code, active = false, onClick = {}, trailingIcon = AppIcons.Dropdown)
            }
            Text(
                stringResource(R.string.event_purchase_draft_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            SceneKeypad()
        }
        val people = accounts.party()
        PurchaseFields(
            EventPurchaseUiState(
                loading = false,
                input = EventPurchaseInput("120", Eur, EventParty.idOf(people.first()), note = stringResource(R.string.guide_sample_pizza)),
                candidates = eventCandidates(people, emptyList(), emptyList(), Eur),
            ),
            EventPurchaseActions(),
        )
    }
}

/**
 * Splitting both purchases of [event]: who shares each of them, and below who will owe whom. [answered] says that an AI's
 * answer filled the shares in.
 */
@Composable
internal fun GuideScene.SplitPage(event: Event, answered: Boolean, toEnd: Boolean) {
    val purchases = event.purchases.reversed()
    val plan = EventSplitPlanner(event.people, RateTable.EMPTY).plan(purchases)
    val anna = event.people[1]
    fun isAnnasPizza(purchase: EventPurchase, person: EventPerson?) = purchase.id == PIZZA_ID && person == anna
    EventScreen(
        stringResource(R.string.event_split_title),
        toEnd = toEnd,
        bottomBar = { FormCtaBar(pluralStringResource(R.plurals.event_split_cta, purchases.size, purchases.size), enabled = true, {}) },
    ) {
        EventSplitSections(
            EventSplitUiState(
                loading = false,
                event = event,
                purchases = purchases,
                input = EventSplitInput(answerProblems = emptyList<Nothing>().takeIf { answered }),
                plan = plan,
                categories = purchases.mapNotNull { it.category },
            ),
            EventSplitActions(),
            aiModifier = Modifier.anchor(EVENT_AI_ANCHOR),
            pillModifier = { purchase, person -> if (isAnnasPizza(purchase, person)) Modifier.anchor(EVENT_ANNA_PILL_ANCHOR) else Modifier },
        )
    }
}

/** Why Denys owes me, on a sheet, with the button for the money that came back. */
@Composable
internal fun GuideScene.WhyDenysOwes(event: Event) {
    val line = event.denysOwesMe() ?: return
    OwedSheetContent(event, line, debt = line.amount, OwedActions(), settleModifier = Modifier.anchor(EVENT_PAID_ANCHOR))
}

/** Denys settles up through me: what he owes Vadym comes off what Vadym owes me. */
internal fun Event.withDenysThroughMe(): Event = copy(routes = denysThroughMe).resettled(debts()::get).first

private val Event.denysThroughMe: SettleRoutes get() = SettleRoutes().with(people.last().id, SettleRoutes.ME)

/** Who settles through whom, on a sheet: Denys's choice is [open], and then I am [chosen]. */
@Composable
internal fun GuideScene.DenysThroughMe(event: Event, open: Boolean, chosen: Boolean) {
    val denys = event.people.last().id
    SettleRoutesContent(
        event,
        if (chosen) event.denysThroughMe else event.routes,
        event.debts()::get,
        opened = denys.takeIf { open },
        onOpen = {},
        onChange = {},
        onDone = {},
        modifiers = RoutesModifiers(
            row = { if (it == denys) Modifier.anchor(EVENT_ROUTE_ROW_ANCHOR) else Modifier },
            pill = { who, through -> if (who == denys && through == SettleRoutes.ME) Modifier.anchor(EVENT_ROUTE_PILL_ANCHOR) else Modifier },
            done = Modifier.anchor(EVENT_ROUTE_DONE_ANCHOR),
        ),
    )
}

/** The way through an AI chat and back: say who had what, take the text there, bring the answer. */
@Composable
internal fun GuideScene.AiSteps(accounts: SampleAccounts, copied: Boolean) {
    val note = stringResource(R.string.event_ai_step_notes)
    NumberedStep(1, note) {
        FinoraTextField(typed(stringResource(R.string.guide_sample_ai_note), started = true), {}, label = note, Modifier.fillMaxWidth())
    }
    NumberedStep(2, stringResource(R.string.event_ai_step_send), text = stringResource(R.string.event_ai_step_send_text)) {
        ScrollableText(aiPrompt(accounts), maxHeight = PromptHeight)
        PrimaryButton(stringResource(if (copied) R.string.event_ai_copied else R.string.event_ai_copy), {}, Modifier.anchor(EVENT_COPY_ANCHOR))
    }
    NumberedStep(3, stringResource(R.string.event_ai_step_paste)) {
        SecondaryButton(stringResource(R.string.event_ai_paste), {}, Modifier.fillMaxWidth().anchor(EVENT_PASTE_ANCHOR), icon = AppIcons.Paste)
    }
}

/** What the drawn phone has room for of the text for the AI. */
private val PromptHeight = 120.dp

/** The text for the AI as it starts: the occasion and the people. */
@Composable
private fun aiPrompt(accounts: SampleAccounts): String {
    val people = listOf(stringResource(R.string.split_me), accounts.vadym.name, accounts.anna.name, accounts.denys.name)
    return stringResource(R.string.guide_sample_ai_prompt, stringResource(R.string.guide_sample_event), people.joinToString("\n") { "- $it" })
}

/** Any AI chat with the text that was pasted there and its answer. The answer says who shared what; the app does the sums. */
@Composable
internal fun GuideScene.AiChat(accounts: SampleAccounts) {
    val me = stringResource(R.string.split_me)
    val (vadym, anna, denys) = listOf(accounts.vadym, accounts.anna, accounts.denys).map { it.name }
    val answer = """
        { "id": 1, "parts": [
          { "amount": "60", "for": {
            "$me": 1, "$vadym": 1, "$anna": 1 } },
          { "amount": "rest", "for": {
            "$me": 1, "$vadym": 1, "$anna": 1,
            "$denys": 1 } } ] }
    """.trimIndent()
    Chat(
        stringResource(R.string.guide_sample_ai_chat),
        AppIcons.Ai,
        listOf(
            ChatMessage(aiPrompt(accounts) + "\n…\n" + stringResource(R.string.guide_sample_ai_note), mine = true),
            ChatMessage(stringResource(R.string.guide_sample_ai_ready) + "\n\n" + answer, mine = false),
        ),
    )
}
