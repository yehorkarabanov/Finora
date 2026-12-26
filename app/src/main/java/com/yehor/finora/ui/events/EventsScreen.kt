package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.event.Event
import com.yehor.finora.ui.guide.PageGuide
import com.yehor.finora.ui.navigation.BindShellFab
import com.yehor.finora.ui.navigation.ShellFabClearance
import com.yehor.finora.ui.navigation.shellBottomPadding
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class EventsViewModel @Inject constructor(repository: EventRepository) : ViewModel() {
    /** Null until loaded, so the empty state doesn't flash. */
    val events: StateFlow<List<Event>?> = repository.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun EventsScreen(onBack: () -> Unit, onAdd: () -> Unit, onOpen: (Long) -> Unit, viewModel: EventsViewModel = hiltViewModel()) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    EventsContent(events, onBack, onAdd, onOpen)
}

/** Every event: those with something to split first, then the finished ones. */
@Composable
internal fun EventsContent(events: List<Event>?, onBack: () -> Unit, onAdd: () -> Unit, onOpen: (Long) -> Unit) {
    val listState = rememberLazyListState()
    val isEmpty = events != null && events.isEmpty()
    if (!isEmpty) BindShellFab(listState, null, stringResource(R.string.event_new), onClick = onAdd)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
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
            )
            return@Scaffold
        }
        val (open, done) = events.orEmpty().partition { it.isOpen }
        val reduceMotion = rememberReduceMotion()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            state = listState,
            contentPadding = PaddingValues(
                start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm,
                bottom = shellBottomPadding + FinoraSpacing.sm + ShellFabClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
        ) {
            listOf(R.string.events_open to open, R.string.events_done to done).filter { it.second.isNotEmpty() }.forEach { (title, group) ->
                item(key = title) {
                    Box(listItemMotion(reduceMotion)) {
                        Column {
                            SectionHeader(stringResource(title))
                            EventGroup(group, onOpen)
                        }
                    }
                }
            }
        }
    }
}

/** The card of [events] that the list and Home share. */
@Composable
internal fun EventGroup(events: List<Event>, onOpen: (Long) -> Unit) {
    GroupedCard(Modifier.fillMaxWidth()) {
        events.forEachIndexed { i, event ->
            if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            EventRow(event, onOpen)
        }
    }
}

// ---- Previews ----

@Composable
private fun EventsPreview(dark: Boolean, events: List<Event>) = PreviewTheme(dark) { EventsContent(events, {}, {}, {}) }

@Preview(name = "Events · light", heightDp = 640)
@Composable
private fun EventsLightPreview() = EventsPreview(false, listOf(previewEvent(), previewEvent(id = 2, split = true)))

@Preview(name = "Events · dark", heightDp = 640)
@Composable
private fun EventsDarkPreview() = EventsPreview(true, listOf(previewEvent(), previewEvent(id = 2, split = true)))

@Preview(name = "No events · dark", heightDp = 640)
@Composable
private fun NoEventsPreview() = EventsPreview(true, emptyList())
