package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasReceipt
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.designsystem.theme.widgets
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.analytics.UpcomingOccurrences
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.recurring.RecurrenceRule
import com.yehor.finora.domain.recurring.RecurrenceUnit
import com.yehor.finora.domain.recurring.RecurringSchedule
import com.yehor.finora.domain.recurring.ScheduleDraftError
import com.yehor.finora.domain.recurring.ScheduleStatus
import com.yehor.finora.domain.recurring.displayState
import com.yehor.finora.ui.analytics.shortDate
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.TransactionRow
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.keys
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.AccountSelectorPill
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.EditorHeaderRow
import com.yehor.finora.ui.operations.FormTags
import com.yehor.finora.ui.operations.QuickAmountRow
import com.yehor.finora.ui.operations.TagsShelfRow
import com.yehor.finora.ui.operations.dayNet
import com.yehor.finora.ui.recurring.DetailsGroup
import com.yehor.finora.ui.recurring.FormPreview
import com.yehor.finora.ui.recurring.HistoryCardPicture
import com.yehor.finora.ui.recurring.HistoryRow
import com.yehor.finora.ui.recurring.HistoryView
import com.yehor.finora.ui.recurring.NameRow
import com.yehor.finora.ui.recurring.NextThirtyDaysCard
import com.yehor.finora.ui.recurring.PreviewRow
import com.yehor.finora.ui.recurring.RecurringCta
import com.yehor.finora.ui.recurring.RecurringCtaLogic
import com.yehor.finora.ui.recurring.RecurringDetailLogic
import com.yehor.finora.ui.recurring.RecurringEditCallbacks
import com.yehor.finora.ui.recurring.RecurringEditUiState
import com.yehor.finora.ui.recurring.RecurringFormState
import com.yehor.finora.ui.recurring.RecurringGroup
import com.yehor.finora.ui.recurring.RecurringHero
import com.yehor.finora.ui.recurring.RecurringReceipt
import com.yehor.finora.ui.recurring.RecurringRow
import com.yehor.finora.ui.recurring.ScheduleActions
import com.yehor.finora.ui.recurring.ScheduleCard
import com.yehor.finora.ui.recurring.UpcomingCard
import com.yehor.finora.ui.recurring.recurringCtaLabel
import com.yehor.finora.ui.recurring.recurringInWidgets
import java.time.LocalDate

private const val FIELDS = "form:fields"
private const val ADD = "form:add"
private const val RENT = "schedule:rent"
private const val PAUSE = "schedule:pause"
private const val UPCOMING = "schedule:upcoming"

/** The rent as it is typed on the form's keypad. */
private const val RENT_AMOUNT = "850"

/** Steps of the chapter, by what they are about. */
private const val STEP_SET_UP = 0
private const val STEP_RECORDS = 1
private const val STEP_PAUSE = 2

/** The first step's beat after which the form is scrolled to the name, and the one after which it is saved. */
private const val FILLED = RENT_AMOUNT.length + 1
private const val SAVED = FILLED + 2

/** A payment that repeats: set up once, recorded by the app, paused when it isn't needed. */
internal val RecurringChapter = GuideChapter(
    topic = GuideTopic.RECURRING,
    title = R.string.guide_recurring_title,
    summary = R.string.guide_recurring_summary,
    icon = { AppIcons.Recurring },
    steps = listOf(
        GuideStep(
            R.string.guide_recurring_1_title,
            R.string.guide_recurring_1_text,
            beats = keys(RENT_AMOUNT) + listOf(wait(600), wait(2_400), tap(ADD)),
        ),
        GuideStep(R.string.guide_recurring_2_title, R.string.guide_recurring_2_text, beats = listOf(wait(1_300), wait(2_600)), mood = NoraMood.HAPPY),
        GuideStep(
            R.string.guide_recurring_3_title,
            R.string.guide_recurring_3_text,
            beats = listOf(tap(RENT), tap(PAUSE), wait(2_200)),
        ),
    ),
    action = GuideAction.RECURRING,
    picture = { RecurringPicture() },
)

@Composable
private fun GuideScene.RecurringPicture() {
    val today = remember { LocalDate.now() }
    // Set up now, due on the first of a month; the later steps are on that day.
    val due = remember(today) {
        val next = today.plusMonths(1).withDayOfMonth(1)
        if (next.minusDays(MUSIC_BEFORE_RENT).isAfter(today)) next else next.plusMonths(1)
    }
    RecordedByItself(due)
    Over(step == STEP_PAUSE) { ScheduleList(sampleSchedules(due.plusMonths(1)), due) }
    Over(reached(STEP_PAUSE, 1)) { SchedulePage(sampleSchedules(due.plusMonths(1)).last(), due) }
    Over(step == STEP_SET_UP) {
        ScheduleForm(due)
        Over(reached(STEP_SET_UP, SAVED)) { ScheduleList(sampleSchedules(due), today) }
    }
}

/** The subscription and the salary come so many days before the rent. */
private const val MUSIC_BEFORE_RENT = 5L
private const val SALARY_BEFORE_RENT = 3L

// ---- The form ----

@Composable
private fun GuideScene.ScheduleForm(due: LocalDate) {
    val accounts = sampleAccounts()
    val rent = sampleCategory("rent")
    val housing = sampleCategory("housing")
    val categories = listOf(housing, rent.copy(parentId = housing.id))
    val filled = reached(STEP_SET_UP, FILLED)
    val name = typed(stringResource(R.string.guide_sample_rent), filled)
    val amount = typedKeys(RENT_AMOUNT, STEP_SET_UP)
    val state = RecurringEditUiState(
        form = RecurringFormState(
            name = name,
            amountText = amount,
            accountId = accounts.card.id,
            categoryId = rent.id.takeIf { filled },
            firstDate = due,
        ),
        loading = false,
        accounts = listOf(PickableAccount(accounts.card, isArchivedOriginal = false)),
        categories = categories,
        errors = if (name.isEmpty()) setOf(ScheduleDraftError.NAME_EMPTY) else emptySet(),
        preview = if (filled) FormPreview.Next(due) else FormPreview.None,
    )
    val callbacks = remember { RecurringEditCallbacks() }
    val cta = RecurringCtaLogic.cta(state)
    Column(Modifier.fillMaxSize().pageBackground()) {
        Box(Modifier.padding(horizontal = pageMargin).padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.xs)) {
            EditorHeaderRow(
                tabs = listOf(R.string.transaction_kind_expense, R.string.transaction_kind_income).map { stringResource(it) },
                selected = 0,
                locked = false,
                onSelect = {},
                onClose = {},
                menu = null,
            )
        }
        val receipt = hasReceipt()
        if (receipt) {
            ReceiptStages(state, callbacks, filled, accounts, Modifier.weight(1f))
        } else ScenePage(FIELDS.takeIf { filled }, Modifier.weight(1f).padding(horizontal = pageMargin), spacing = FinoraSpacing.sm) {
            FormAmount(amount, accounts)
            GroupedCard(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm).anchor(FIELDS)) {
                NameRow(state, {})
                FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                CategoryShelfRow(CategoryTree(categories), CategoryType.EXPENSE, state.form.categoryId, false, false, {})
                FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                TagsShelfRow(FormTags(emptyList(), emptySet()), editing = false, onEditingChange = {})
            }
            TitledSection(stringResource(R.string.recurring_form_schedule_section), Modifier.padding(top = FinoraSpacing.sm)) {
                ScheduleCard(state, callbacks)
            }
            PreviewRow(state)
        }
        Box(Modifier.anchor(ADD)) {
            FormCtaBar(
                // The keypad of two steps leads to the second one.
                if (receipt && !filled) stringResource(R.string.editor_next) else recurringCtaLabel(cta, amount.takeIf { it.isNotEmpty() && !receipt }?.let { "$it ${Eur.symbol}" }),
                enabled = cta is RecurringCta.Ready || (receipt && !filled),
                onClick = {},
            )
        }
    }
}

/** The form in two steps: the keypad, and the receipt once the amount is typed. */
@Composable
private fun GuideScene.ReceiptStages(state: RecurringEditUiState, callbacks: RecurringEditCallbacks, filled: Boolean, accounts: SampleAccounts, modifier: Modifier) {
    ScenePage(null, modifier.padding(horizontal = pageMargin)) {
        if (filled) {
            Column { RecurringReceipt(state, callbacks, LocalDate.now(), {}, {}, {}) }
        } else {
            FormAmount(state.form.amountText, accounts)
        }
    }
}

/** The form's first screen: the amount, the account and the keypad. */
@Composable
private fun GuideScene.FormAmount(amount: String, accounts: SampleAccounts) {
    Column(
        Modifier.fillMaxWidth().padding(top = FinoraSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        EditorAmount("−", amount, Eur.symbol, sampleSymbols(), isError = false)
        AccountSelectorPill(accounts.card, balance = null, symbols = sampleSymbols(), onClick = {})
        QuickAmountRow(amount, Eur.symbol, {})
        SceneKeypad()
    }
}

// ---- The schedules ----

/** A subscription, the salary, and the rent due on [due]. */
@Composable
private fun sampleSchedules(due: LocalDate): List<RecurringSchedule> {
    val card = sampleAccounts().card
    return listOf(
        schedule(
            4,
            stringResource(R.string.guide_sample_music),
            sampleCategory("subscriptions"),
            null,
            "9.99",
            due.minusDays(MUSIC_BEFORE_RENT),
            card,
        ),
        schedule(
            3,
            stringResource(R.string.default_category_salary),
            sampleCategory("salary"),
            null,
            "1920",
            due.minusDays(SALARY_BEFORE_RENT),
            card,
        ),
        schedule(2, stringResource(R.string.guide_sample_rent), sampleCategory("rent"), sampleCategory("housing"), "850", due, card),
    )
}

private fun schedule(
    id: Long,
    name: String,
    category: Category,
    parent: Category?,
    amount: String,
    next: LocalDate,
    account: Account,
) = RecurringSchedule(
    id = id,
    name = name,
    kind = if (category.type == CategoryType.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE,
    account = account,
    money = money(amount),
    category = category,
    categoryPath = listOfNotNull(parent, category),
    tags = emptyList(),
    rule = RecurrenceRule(RecurrenceUnit.MONTH, 1),
    startDate = next.minusMonths(1),
    endDate = null,
    nextDate = next,
    status = ScheduleStatus.ACTIVE,
    createdAt = 0,
    updatedAt = 0,
)

@Composable
private fun GuideScene.ScheduleList(schedules: List<RecurringSchedule>, today: LocalDate) {
    MoreScreen(stringResource(R.string.more_recurring), fab = stringResource(R.string.recurring_add)) {
        NextThirtyDaysCard(UpcomingOccurrences.build(schedules, emptySet(), today), today)
        RecurringGroup(
            R.string.recurring_list_upcoming,
            schedules.map { RecurringRow(it, it.displayState(), issue = null) },
            today,
            onOpen = {},
            rowModifier = { if (it.schedule.id == schedules.last().id) Modifier.anchor(RENT) else Modifier },
        )
    }
}

/** The page of the rent: what it does next, the button that pauses it, and what it has recorded, which stays. */
@Composable
private fun GuideScene.SchedulePage(active: RecurringSchedule, recorded: LocalDate) {
    val paused = reached(STEP_PAUSE, 2)
    val schedule = if (paused) active.copy(status = ScheduleStatus.PAUSED) else active
    MoreScreen(
        if (recurringInWidgets) schedule.name else stringResource(R.string.recurring_detail_title),
        actions = { RoundActions(AppIcons.Edit, AppIcons.More) },
    ) {
        ScenePage(UPCOMING.takeIf { reached(STEP_PAUSE, 3) }, below = FinoraSpacing.lg) {
            val upcoming = RecurringDetailLogic.upcoming(schedule)
            val history = listOf(HistoryRow.Generated(recorded, operationId = 1, money = -schedule.money))
            // On widgets the dates to come are circles under the amount.
            val hero = if (recurringInWidgets) Modifier.anchor(UPCOMING) else Modifier
            RecurringHero(schedule, hero, history, upcoming, today = recorded)
            ScheduleActions(paused, {}, {}, {}, Modifier.anchor(PAUSE))
            DetailsGroup(schedule)
            if (!recurringInWidgets) Box(Modifier.anchor(UPCOMING)) { UpcomingCard(schedule, upcoming, schedule.displayState()) }
            HistoryCardPicture(HistoryView(history, hasMore = false))
        }
    }
}

// ---- What the schedules record ----

/** History on the day the rent is due: it is there at once, and so is everything that came due while nobody looked. */
@Composable
private fun GuideScene.RecordedByItself(due: LocalDate) {
    val accounts = sampleAccounts()
    val coffee = sampleEntry(1, stringResource(R.string.guide_sample_coffee), sampleCategory("restaurants_cafes"), accounts.card, "3.50", hour = 9)
    val rent = recorded(2, stringResource(R.string.guide_sample_rent), sampleCategory("rent"), accounts, "850")
    val salary = recorded(3, stringResource(R.string.default_category_salary), sampleCategory("salary"), accounts, "1920")
    val music = recorded(4, stringResource(R.string.guide_sample_music), sampleCategory("subscriptions"), accounts, "9.99")
    TabScreen(
        Tab.TRANSACTIONS,
        actions = { HistoryActions() },
        fab = stringResource(R.string.transactions_add),
    ) {
        val inWidgets = MaterialTheme.widgets
        if (!inWidgets) SearchField("", {}, stringResource(R.string.transactions_search_hint))
        Column {
            Day(stringResource(R.string.transactions_day_today) + " · " + dayName(due), due) {
                TransactionRow(coffee, {})
                Appear(reached(STEP_RECORDS, 1)) { TransactionRow(rent, {}) }
            }
            Appear(reached(STEP_RECORDS, 2)) {
                Column {
                    Day(dayName(due.minusDays(SALARY_BEFORE_RENT)), due.minusDays(SALARY_BEFORE_RENT), salary) { TransactionRow(salary, {}) }
                    Day(dayName(due.minusDays(MUSIC_BEFORE_RENT)), due.minusDays(MUSIC_BEFORE_RENT), music) { TransactionRow(music, {}) }
                }
            }
        }
    }
}

/** An entry a schedule has made: at the very start of its day, with the mark that says so. */
@Composable
private fun recorded(id: Long, title: String, category: Category, accounts: SampleAccounts, amount: String): TransactionItem =
    sampleEntry(id, title, category, accounts.card, amount, hour = 0).copy(recurringScheduleId = id)

@Composable
private fun dayName(date: LocalDate): String = shortDate(date, date, LocalConfiguration.current.locales[0])

@Composable
private fun Day(name: String, date: LocalDate, vararg of: TransactionItem, entries: @Composable () -> Unit) =
    HistoryDay(name, date, dayNet(of.toList()), Modifier.padding(bottom = if (MaterialTheme.widgets) WidgetGap else FinoraSpacing.lg), entries)
