package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yehor.finora.R
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.designsystem.component.display.EmptyArt
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.balances
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.isSettled
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.ui.analytics.InRussian
import com.yehor.finora.ui.guide.PageGuide
import com.yehor.finora.ui.navigation.BindShellFab
import com.yehor.finora.ui.navigation.ShellFabClearance
import com.yehor.finora.ui.navigation.shellBottomPadding
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class EventsViewModel @Inject constructor(repository: EventRepository, accounts: AccountRepository) : ViewModel() {
    /** Null until loaded, so the empty state doesn't flash. */
    val events: StateFlow<EventsUiState?> = combine(repository.observeAll(), accounts.observeAll()) { events, accounts -> EventsUiState(events, accounts.balances()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Every event, and what every account has now: a debt says whether the money came back. */
data class EventsUiState(val events: List<Event>, val balances: Map<Long, Money> = emptyMap()) {
    /** By what they wait for: to be split, for money, for nothing. */
    val groups: List<Pair<Int, List<Event>>>
        get() {
            val (open, split) = events.partition { it.isOpen }
            val (settled, waiting) = split.partition { it.isSettled(balances::get) }
            return listOf(R.string.events_open to open, R.string.events_waiting to waiting, R.string.events_settled to settled).filter { it.second.isNotEmpty() }
        }
}

@Composable
fun EventsScreen(onBack: () -> Unit, onAdd: () -> Unit, onOpen: (Long) -> Unit, viewModel: EventsViewModel = hiltViewModel()) {
    val state by viewModel.events.collectAsStateWithLifecycle()
    EventsContent(state, onBack, onAdd, onOpen)
}

/** Every event: those with something to split first, then those that wait for money, then the settled ones. */
@Composable
internal fun EventsContent(state: EventsUiState?, onBack: () -> Unit, onAdd: () -> Unit, onOpen: (Long) -> Unit) {
    val listState = rememberLazyListState()
    val isEmpty = state?.events?.isEmpty() == true
    if (!isEmpty) BindShellFab(listState, null, stringResource(R.string.event_new), onClick = onAdd)
    PageScaffold(
        topBar = {
            Column {
                TopBar(stringResource(R.string.more_events), onBack)
                PageGuide()
            }
        },
    ) { padding ->
        if (isEmpty) {
            EmptyState(
                icon = AppIcons.Event,
                title = stringResource(R.string.events_empty_title),
                body = stringResource(R.string.events_empty_body),
                modifier = Modifier.padding(padding).padding(bottom = shellBottomPadding),
                actionLabel = stringResource(R.string.event_new),
                onAction = onAdd,
                art = EmptyArt.Salute,
            )
            return@PageScaffold
        }
        val reduceMotion = rememberReduceMotion()
        val inWidgets = eventsInWidgets
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            state = listState,
            contentPadding = PaddingValues(
                start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm,
                bottom = shellBottomPadding + FinoraSpacing.sm + ShellFabClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(if (inWidgets) WidgetGap else FinoraSpacing.lg),
        ) {
            state?.groups.orEmpty().forEach { (title, group) ->
                // What waits for something has cards, and they say for what; the rest is a list.
                if (inWidgets && title != R.string.events_settled) {
                    items(group, key = { it.id }) { EventCard(it, onOpen, listItemMotion(reduceMotion), state?.balances.orEmpty()::get) }
                    return@forEach
                }
                item(key = title) {
                    Box(listItemMotion(reduceMotion)) {
                        TitledSection(stringResource(title)) { EventGroup(group, onOpen, settled = inWidgets, debtOf = state?.balances.orEmpty()::get) }
                    }
                }
            }
        }
    }
}

/** The card of [events] that the list and Home share. */
@Composable
internal fun EventGroup(
    events: List<Event>,
    onOpen: (Long) -> Unit,
    /** All of them are, and a title says it: a row has their month instead. */
    settled: Boolean = false,
    debtOf: (accountId: Long) -> Money? = { null },
) {
    GroupedCard(Modifier.fillMaxWidth()) {
        events.forEachIndexed { i, event ->
            if (i > 0) EventDivider()
            EventRow(event, onOpen, note = if (settled) event.monthText() else null, debtOf = debtOf)
        }
    }
}

// ---- Previews ----

@Composable
private fun EventsPreview(dark: Boolean, events: List<Event>, balances: Map<Long, Money> = emptyMap()) = PreviewTheme(dark) { EventsContent(EventsUiState(events, balances), {}, {}, {}) }

@Preview(name = "Events · light", heightDp = 640)
@Composable
internal fun EventsLightPreview() = EventsPreview(false, listOf(previewEvent(), previewEvent(id = 2, split = true)))

@Preview(name = "Events · dark", heightDp = 640)
@Composable
private fun EventsDarkPreview() = EventsPreview(true, listOf(previewEvent(), previewEvent(id = 2, split = true)))

@Preview(name = "No events · dark", heightDp = 640)
@Composable
internal fun NoEventsPreview() = EventsPreview(true, emptyList())

@Preview(name = "Events, Russian · dark", heightDp = 780)
@Composable
private fun EventsRussianDarkPreview() = InRussian {
    val open = previewEvent().copy(name = "Новый год")
    val waits = previewEvent(id = 2, split = true).copy(name = "Выходные в горах")
    val alone = previewEvent(id = 3, split = true).let { it.copy(name = "День рождения", people = emptyList(), purchases = it.purchases.filterIsInstance<MyPurchase>().map { mine -> mine.copy(expense = mine.expense.copy(split = null), onlyMine = true) }) }
    EventsPreview(true, listOf(open, waits, alone))
}
