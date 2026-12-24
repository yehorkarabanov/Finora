package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.SplitBar
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FinoraTextField
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.ChipsRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowChip
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.navigation.AddFab
import com.yehor.finora.designsystem.component.navigation.AddFabBottomOffsetDp
import com.yehor.finora.designsystem.component.navigation.AddFabHeightDp
import com.yehor.finora.designsystem.component.navigation.FabMode
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.analytics.stepDateLabel
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormTextRow
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.NoteShelfRow
import com.yehor.finora.ui.operations.ShelfIcon
import com.yehor.finora.ui.operations.ShelfRow
import com.yehor.finora.ui.operations.ShelfValue
import java.time.LocalDate

/*
 * The screens of an event for the drawn phone. They exist only in pull request #120, so they are assembled here from what
 * the app has already. When it merges, the app's own content takes their place, with a sample `Event` as state:
 *
 * NewEventForm → EventFormContent, PeopleChoice → the content of EventPeopleSheet, EventPage → EventDetailContent,
 * TheirPurchaseForm → EventPurchaseContent, SplitPage → EventSplitContent, OwedLists → OwedLists, AiSteps → AiSteps.
 *
 * Those scroll by themselves; [EventScreen] scrolls for the scene, so either it stays around their parts or they take a
 * scroll state. The new icons (Event, Ai, Paste, Share, AddPeople) and the avatars come with them.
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

/** Anchors of [TheirPurchaseForm], [SplitPage] and [AiSteps]. */
internal const val EVENT_ADD_PURCHASE_ANCHOR = "event:addPurchase"
internal const val EVENT_AI_ANCHOR = "event:ai"
internal const val EVENT_COPY_ANCHOR = "event:copy"
internal const val EVENT_PASTE_ANCHOR = "event:paste"

/** I paid 300 for the groceries and all four shared them. */
private const val GROCERIES = "300"
private const val GROCERIES_EACH = "75"

/** Vadym paid for the pizza. */
private const val PIZZA = "120"

/** Who shared the pizza: what it is [pizzaEach], and what is left of Vadym's 75 for the groceries after my part of it. */
internal enum class EventShares(val pizzaEach: String, val vadymOwesMe: String, val annaHadPizza: Boolean) {
    EQUAL(pizzaEach = "30", vadymOwesMe = "45", annaHadPizza = true),
    WITHOUT_ANNA(pizzaEach = "40", vadymOwesMe = "35", annaHadPizza = false),
}

/** [from] owes [to] this [amount]; null is me. */
private class Owes(val from: Account, val to: Account?, val amount: String)

private fun owedToMe(accounts: SampleAccounts, shares: EventShares) = listOf(
    Owes(accounts.vadym, null, shares.vadymOwesMe),
    Owes(accounts.anna, null, GROCERIES_EACH),
    Owes(accounts.denys, null, GROCERIES_EACH),
)

private fun owedToVadym(accounts: SampleAccounts, shares: EventShares) = listOfNotNull(
    Owes(accounts.anna, accounts.vadym, shares.pizzaEach).takeIf { shares.annaHadPizza },
    Owes(accounts.denys, accounts.vadym, shares.pizzaEach),
)

/** "Vadym → me". */
@Composable
private fun Owes.text(): String =
    stringResource(R.string.guide_soon_event_owes, from.name, to?.name ?: stringResource(R.string.guide_soon_event_owes_me))

/** What "Share the result" sends: the event's name, then a line per debt. */
@Composable
internal fun owedMessage(accounts: SampleAccounts, shares: EventShares): String {
    val lines = (owedToMe(accounts, shares) + owedToVadym(accounts, shares)).map { "${it.text()}: ${money(it.amount).format()}" }
    return (listOf(stringResource(R.string.guide_sample_event), "") + lines).joinToString("\n")
}

/** Room under a page for the tab bar in front of it. */
private val TabBarRoom = 88.dp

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
        stringResource(R.string.guide_soon_event_new),
        bottomBar = { FormCtaBar(stringResource(R.string.guide_soon_event_cta_create), enabled = true, {}, Modifier.anchor(EVENT_CREATE_ANCHOR)) },
    ) {
        GroupedCard(Modifier.fillMaxWidth()) {
            FormTextRow(
                icon = { RoundIcon(EventIcon, MaterialTheme.colorScheme.primary) },
                label = stringResource(R.string.guide_soon_event_name),
                value = typed(stringResource(R.string.guide_sample_event), started = true),
                onValueChange = {},
                hint = stringResource(R.string.guide_soon_event_name_hint),
            )
        }
        GroupedCard(Modifier.fillMaxWidth().anchor(EVENT_PEOPLE_ANCHOR)) {
            ChipsRow(
                icon = AppIcons.People,
                title = stringResource(R.string.guide_soon_event_people),
                emptyText = stringResource(R.string.guide_soon_event_people_empty),
                chips = chosen.map { RowChip(it.name, removeLabel = "", onRemove = {}, color = it.ink()) },
                onClick = {},
            )
        }
        Text(
            stringResource(R.string.guide_soon_event_people_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = FinoraSpacing.xs),
        )
    }
}


/** `AppIcons.Event` once it is there; the same picture. */
private val EventIcon get() = IconCatalog.get("events")

/** Stands for `AppIcons.Ai`. */
private val AiIcon get() = AppIcons.Idea

/** The account's own color, readable in both themes. */
@Composable
private fun Account.ink(): Color = MaterialTheme.finance.accent(ColorPalette.resolve(color, ColorPalette.ACCOUNT_DEFAULT))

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
                    icon = { PersonIcon(person) },
                    subtitle = person.currency.code,
                )
            }
    }
    PrimaryButton(stringResource(R.string.transaction_form_tags_done), {}, Modifier.anchor(EVENT_PEOPLE_DONE_ANCHOR))
}

@Composable
private fun PersonIcon(person: Account) = IconBadge(person.icon, person.color, ColorPalette.ACCOUNT_DEFAULT)

/**
 * The event's page with its purchases so far, all of them still to split or, with [split], divided. [addShown] is the add
 * button and [dialOpen] its three choices.
 */
@Composable
internal fun GuideScene.EventPage(
    accounts: SampleAccounts,
    groceries: Boolean,
    pizza: Boolean,
    split: EventShares?,
    toEnd: Boolean,
    addShown: Boolean,
    dialOpen: Boolean,
) {
    EventScreen(
        stringResource(R.string.guide_sample_event),
        toEnd = toEnd,
        actions = {
            RoundIconButton(AppIcons.Edit, null, {})
            RoundIconButton(AppIcons.More, null, {})
        },
        bottomRoom = TabBarRoom,
    ) {
        EventSum(accounts, purchases = listOf(groceries, pizza).count { it }, isSplit = split != null, spent = if (pizza) "420" else GROCERIES)
        if (!groceries) EmptyCard(stringResource(R.string.guide_soon_event_no_purchases), icon = AppIcons.Receipt)
        if (split != null) WhoOwesWhom(accounts, split)
        if (groceries) {
            Column {
                SectionHeader(stringResource(if (split == null) R.string.guide_soon_events_open else R.string.guide_soon_events_done))
                GroupedCard(Modifier.fillMaxWidth()) {
                    Appear(pizza) {
                        Column {
                            PurchaseRow(
                                stringResource(R.string.guide_sample_pizza),
                                sampleCategory("restaurants_cafes"),
                                PIZZA,
                                payer = accounts.vadym,
                                note = split?.let { myShare(it.pizzaEach) } ?: stringResource(R.string.guide_soon_event_draft),
                            )
                            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        }
                    }
                    PurchaseRow(
                        stringResource(R.string.guide_sample_supermarket),
                        sampleCategory("groceries"),
                        GROCERIES,
                        payer = null,
                        note = split?.let { myShare(GROCERIES_EACH) } ?: stringResource(R.string.guide_soon_event_mark_unsplit),
                    )
                }
            }
        }
    }
    TabBar(Tab.DASHBOARD)
    if (addShown) AddPurchase(dialOpen)
}

@Composable
private fun myShare(amount: String): String = stringResource(R.string.split_my_share_value, money(amount).format())

/** What was spent together and by how many, how much of it is split, and the two ways to split the rest. */
@Composable
private fun GuideScene.EventSum(accounts: SampleAccounts, purchases: Int, isSplit: Boolean, spent: String) {
    val scheme = MaterialTheme.colorScheme
    val people = listOf(accounts.vadym, accounts.anna, accounts.denys)
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(FinoraSpacing.xl), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            Overline(stringResource(R.string.guide_soon_event_spent_together))
            if (purchases == 0) {
                Text(
                    stringResource(R.string.guide_soon_event_no_purchases_yet),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                AmountText(money(spent).format(), MaterialTheme.typography.headlineMedium, scheme.onSurface, animate = !still)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                // Overlapping, as the app's avatars do.
                Row(horizontalArrangement = Arrangement.spacedBy(-FinoraSpacing.sm)) {
                    people.forEach {
                        val ink = it.ink()
                        RoundIcon(
                            IconCatalog.get(it.icon),
                            ink,
                            size = FinoraSize.badgeSm,
                            container = ink.copy(alpha = FinoraAlpha.TINT).compositeOver(scheme.surfaceContainer),
                        )
                    }
                }
                val count = people.size + 1
                Text(
                    pluralStringResource(R.plurals.guide_soon_event_people_with_me, count, count),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (purchases > 0) {
                SplitBar(listOf(1f to if (isSplit) scheme.primary else scheme.surfaceContainerHighest))
                Text(
                    if (isSplit) stringResource(R.string.guide_soon_event_all_split) else stringResource(R.string.guide_soon_event_progress, 0, purchases),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (purchases > 0 && !isSplit) {
                PrimaryButton(splitLabel(purchases), {}, Modifier.anchor(EVENT_SPLIT_ANCHOR))
                SecondaryButton(stringResource(R.string.guide_soon_event_split_ai), {}, Modifier.fillMaxWidth(), icon = AiIcon)
            }
        }
    }
}

/** "Split 2 purchases". */
@Composable
private fun splitLabel(purchases: Int): String = pluralStringResource(R.plurals.guide_soon_event_split_cta, purchases, purchases)

/** One purchase: who paid ([payer], null for me) and when; [note] is under the amount. */
@Composable
private fun PurchaseRow(title: String, category: Category, amount: String, payer: Account?, note: String) {
    ListRow(
        icon = { CategoryIcon(category) },
        title = title,
        subtitle = paidLine(payer),
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                AmountText(money(amount).format(), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun CategoryIcon(category: Category) = IconBadge(category.icon, category.color, ColorPalette.defaultFor(category.type))

/** "Vadym paid · 31 Dec". */
@Composable
private fun paidLine(payer: Account?): String {
    val paid = if (payer == null) stringResource(R.string.guide_soon_event_paid_by_me) else stringResource(R.string.guide_soon_event_paid_by, payer.name)
    val today = LocalDate.now()
    return paid + " · " + stepDateLabel(today, today, LocalConfiguration.current.locales[0])
}

/** The app's add button on the event's page, and the three ways to add a purchase while it is [open]. */
@Composable
private fun GuideScene.AddPurchase(open: Boolean) {
    val dial = listOf(
        SpeedDialItem(stringResource(R.string.guide_soon_event_add_saved), AppIcons.Receipt) {},
        SpeedDialItem(stringResource(R.string.guide_soon_event_add_theirs), AppIcons.People) {},
        SpeedDialItem(stringResource(R.string.guide_soon_event_add_mine), AppIcons.Expense) {},
    )
    AddFab(FabMode.EXTENDED, open, {}, stringResource(R.string.guide_soon_event_purchase_new), dial)
    // The button and its rows cannot be marked: these stand where the button and the middle row are.
    Box(Modifier.fillMaxSize().padding(end = FinoraSpacing.xl, bottom = AddFabBottomOffsetDp.dp), Alignment.BottomEnd) {
        Spacer(Modifier.size(AddFabHeightDp.dp).anchor(EVENT_FAB_ANCHOR))
        Spacer(Modifier.padding(bottom = MiddleDialRow).size(FinoraSize.touch).anchor(EVENT_THEIRS_ANCHOR))
    }
}

/** How far the middle row of the add button's choices is above the button's foot: the button, one row and two gaps. */
private val MiddleDialRow = 122.dp

/** Somebody else's purchase while it is added: a draft that Vadym paid for. */
@Composable
internal fun GuideScene.TheirPurchaseForm(accounts: SampleAccounts) {
    val symbols = sampleSymbols()
    EventScreen(
        stringResource(R.string.guide_soon_event_purchase_new),
        bottomBar = {
            FormCtaBar(stringResource(R.string.guide_soon_event_cta_add_purchase), enabled = true, {}, Modifier.anchor(EVENT_ADD_PURCHASE_ANCHOR))
        },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            EditorAmount("", PIZZA, Eur.symbol, symbols, isError = false)
            Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                AccountSelectorPill(accounts.vadym, null, symbols, {})
                FilterPill(Eur.code, active = false, onClick = {}, trailingIcon = AppIcons.Dropdown)
            }
            Text(
                stringResource(R.string.guide_soon_event_purchase_draft_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            SceneKeypad()
        }
        GroupedCard(Modifier.fillMaxWidth()) {
            NoteShelfRow(
                stringResource(R.string.guide_soon_event_purchase_what),
                stringResource(R.string.guide_soon_event_purchase_what_hint),
                stringResource(R.string.guide_sample_pizza),
                isTooLong = false,
                onChange = {},
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            ShelfRow({ ShelfIcon(AppIcons.Calendar) }, stringResource(R.string.transaction_form_date), {}, trailing = {
                ShelfValue(stringResource(R.string.transactions_day_today))
            })
        }
    }
}

/**
 * Splitting both purchases: who shares each of them, and below who will owe whom. [answered] says that an AI's answer
 * filled the shares in.
 */
@Composable
internal fun GuideScene.SplitPage(accounts: SampleAccounts, shares: EventShares, answered: Boolean, toEnd: Boolean) {
    EventScreen(
        stringResource(R.string.guide_soon_event_split_title),
        toEnd = toEnd,
        bottomBar = { FormCtaBar(splitLabel(2), enabled = true, {}) },
    ) {
        GroupedCard(Modifier.fillMaxWidth().anchor(EVENT_AI_ANCHOR)) {
            NavigationRow(
                AiIcon,
                stringResource(R.string.guide_soon_event_split_ai),
                {},
                subtitle = stringResource(R.string.guide_soon_event_split_ai_subtitle),
            )
        }
        if (answered) StatusBanner(stringResource(R.string.guide_soon_event_answer_filled), icon = AiIcon)
        Column {
            SectionHeader(stringResource(R.string.guide_soon_event_split_recorded))
            Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                PlannedPurchase(
                    stringResource(R.string.guide_sample_supermarket),
                    sampleCategory("groceries"),
                    GROCERIES,
                    payer = null,
                    each = GROCERIES_EACH,
                    others = listOf(accounts.vadym, accounts.anna, accounts.denys),
                )
                PlannedPurchase(
                    stringResource(R.string.guide_sample_pizza),
                    sampleCategory("restaurants_cafes"),
                    PIZZA,
                    payer = accounts.vadym,
                    each = shares.pizzaEach,
                    others = listOfNotNull(accounts.vadym, accounts.anna.takeIf { shares.annaHadPizza }, accounts.denys),
                )
            }
        }
        Column {
            SectionHeader(stringResource(R.string.guide_soon_event_split_result))
            OwedLists(accounts, shares)
        }
    }
}

/** A purchase as it will be split: my share and the same for each of the [others]. My part of somebody else's needs a category. */
@Composable
private fun PlannedPurchase(title: String, category: Category, amount: String, payer: Account?, each: String, others: List<Account>) {
    GroupedCard(Modifier.fillMaxWidth()) {
        SelectableRow(
            title = title,
            selected = true,
            onClick = {},
            icon = { CategoryIcon(category) },
            subtitle = paidLine(payer),
            value = { AmountText(money(amount).format(), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false) },
        )
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        ShelfRow(
            icon = { RoundIcon(AppIcons.People, MaterialTheme.colorScheme.primary) },
            label = stringResource(R.string.guide_soon_event_split_shares),
            onClick = {},
            supporting = others.joinToString(" · ") { "${it.name} $each" },
            trailing = { ShelfValue(myShare(each)) },
        )
        if (payer != null) {
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            CategoryShelfRow(
                CategoryTree(listOf(category)),
                CategoryType.EXPENSE,
                category.id,
                showUncategorized = false,
                showError = false,
                onClick = {},
            )
        }
    }
}

/** Who owes whom on the event's page, and the button that sends it to them. */
@Composable
private fun GuideScene.WhoOwesWhom(accounts: SampleAccounts, shares: EventShares) {
    Column {
        SectionHeader(stringResource(R.string.guide_soon_event_owed_title))
        OwedLists(accounts, shares)
        SecondaryButton(
            stringResource(R.string.guide_soon_event_share_result),
            {},
            Modifier.fillMaxWidth().padding(top = FinoraSpacing.md).anchor(EVENT_SHARE_ANCHOR),
        )
    }
}

/** The debts to me, then those between the others, which are never written to my accounts. */
@Composable
private fun OwedLists(accounts: SampleAccounts, shares: EventShares) {
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        OwedCard(owedToMe(accounts, shares), MaterialTheme.colorScheme.onSurface)
        Text(
            stringResource(R.string.guide_soon_event_owed_others),
            Modifier.padding(start = FinoraSpacing.xs, top = FinoraSpacing.xs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OwedCard(owedToVadym(accounts, shares), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun OwedCard(lines: List<Owes>, amountColor: Color) {
    GroupedCard(Modifier.fillMaxWidth()) {
        lines.forEachIndexed { index, line ->
            if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            ListRow(
                icon = { PersonIcon(line.from) },
                title = line.text(),
                subtitle = null,
                trailing = { AmountText(money(line.amount).format(), AmountStyle, amountColor, animate = false) },
            )
        }
    }
}

/** Lines of the text for the AI that the sheet has room for. */
private const val PROMPT_LINES = 6

/** The way through an AI chat and back: say who had what, take the text there, bring the answer. */
@Composable
internal fun GuideScene.AiSteps(accounts: SampleAccounts, copied: Boolean) {
    val note = stringResource(R.string.guide_soon_event_ai_step_notes)
    AiStep(1, note) {
        FinoraTextField(typed(stringResource(R.string.guide_sample_ai_note), started = true), {}, label = note, Modifier.fillMaxWidth())
    }
    AiStep(2, stringResource(R.string.guide_soon_event_ai_step_send), stringResource(R.string.guide_soon_event_ai_step_send_text)) {
        Text(
            aiPrompt(accounts),
            Modifier
                .fillMaxWidth()
                .clip(FinoraShape.lg)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(FinoraSpacing.md),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = PROMPT_LINES,
        )
        PrimaryButton(
            stringResource(if (copied) R.string.guide_soon_event_ai_copied else R.string.guide_soon_event_ai_copy),
            {},
            Modifier.anchor(EVENT_COPY_ANCHOR),
        )
    }
    AiStep(3, stringResource(R.string.guide_soon_event_ai_step_paste)) {
        SecondaryButton(stringResource(R.string.guide_soon_event_ai_paste), {}, Modifier.fillMaxWidth().anchor(EVENT_PASTE_ANCHOR))
    }
}

/** One step of the instruction: its [number] on a disc, the [title], an optional [text] and the [content] below. */
@Composable
private fun AiStep(number: Int, title: String, text: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            Box(Modifier.size(FinoraSize.badgeSm).background(primary.copy(alpha = FinoraAlpha.TINT), CircleShape), Alignment.Center) {
                Text("$number", style = MaterialTheme.typography.labelLarge, color = primary)
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        content()
    }
}

/** The text for the AI as it starts: the occasion and the people. */
@Composable
private fun aiPrompt(accounts: SampleAccounts): String {
    val people = listOf(stringResource(R.string.split_me), accounts.vadym.name, accounts.anna.name, accounts.denys.name)
    return stringResource(R.string.guide_soon_event_ai_prompt, stringResource(R.string.guide_sample_event), people.joinToString("\n") { "- $it" })
}

/** Any AI chat with the text that was pasted there and its answer. The answer says who shared what; the app does the sums. */
@Composable
internal fun GuideScene.AiChat(accounts: SampleAccounts) {
    val me = stringResource(R.string.split_me)
    val answer = """
        { "id": 2, "parts": [
          { "amount": "rest", "for": {
            "$me": 1,
            "${accounts.vadym.name}": 1,
            "${accounts.denys.name}": 1 } } ] }
    """.trimIndent()
    Chat(
        stringResource(R.string.guide_sample_ai_chat),
        AiIcon,
        listOf(
            ChatMessage(aiPrompt(accounts) + "\n…\n" + stringResource(R.string.guide_sample_ai_note), mine = true),
            ChatMessage(stringResource(R.string.guide_sample_ai_ready) + "\n\n" + answer, mine = false),
        ),
    )
}
