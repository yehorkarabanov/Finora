package com.yehor.finora.ui.navigation.entries

import androidx.compose.runtime.remember
import androidx.navigation3.runtime.EntryProviderScope
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.events.EventDetailActions
import com.yehor.finora.ui.events.EventDetailScreen
import com.yehor.finora.ui.events.EventDetailViewModel
import com.yehor.finora.ui.events.EventFormScreen
import com.yehor.finora.ui.events.EventFormViewModel
import com.yehor.finora.ui.events.EventPurchaseScreen
import com.yehor.finora.ui.events.EventPurchaseViewModel
import com.yehor.finora.ui.events.EventSplitScreen
import com.yehor.finora.ui.events.EventSplitViewModel
import com.yehor.finora.ui.events.EventsScreen
import com.yehor.finora.ui.guide.GuidedPage
import com.yehor.finora.ui.navigation.AccountDetail
import com.yehor.finora.ui.navigation.EventDetail
import com.yehor.finora.ui.navigation.EventEdit
import com.yehor.finora.ui.navigation.EventNew
import com.yehor.finora.ui.navigation.EventPurchaseForm
import com.yehor.finora.ui.navigation.EventSplit
import com.yehor.finora.ui.navigation.Events
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.TransactionEdit
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.navigation.editRoute
import com.yehor.finora.ui.navigation.keyedViewModel
import com.yehor.finora.ui.navigation.rememberNavigate
import com.yehor.finora.ui.operations.EditorMode

/** Events: the list, one event, its forms and the page that splits it. */
fun EntryProviderScope<FinoraRoute>.eventsEntries(navigator: FinoraNavigator) {
    entry<Events> {
        val navigate = rememberNavigate(navigator)
        GuidedPage(GuideTopic.EVENTS, navigate) {
            EventsScreen(onBack = navigator::goBack, onAdd = { navigate(EventNew) }, onOpen = { navigate(EventDetail(it)) })
        }
    }
    entry<EventNew> { key ->
        EventFormScreen(
            onBack = navigator::goBack,
            // The new event takes the form's place, so Back leads to the list.
            onSaved = { navigator.replaceTop(EventDetail(it)) },
            viewModel = keyedViewModel<EventFormViewModel.Factory, _, _>(key),
        )
    }
    entry<EventEdit> { key ->
        EventFormScreen(
            onBack = navigator::goBack,
            onSaved = { navigator.goBack() },
            viewModel = keyedViewModel<EventFormViewModel.Factory, _, _>(key),
        )
    }
    entry<EventDetail> { key ->
        val navigate = rememberNavigate(navigator)
        val actions = remember(navigate, key) {
            EventDetailActions(
                onBack = navigator::goBack,
                onEdit = { navigate(EventEdit(key.id)) },
                onAddMine = { navigate(TransactionNew(eventId = key.id)) },
                onAddTheirs = { navigate(EventPurchaseForm(key.id)) },
                onOpenExpense = { navigate(it.editRoute()) },
                onOpenDraft = { navigate(EventPurchaseForm(key.id, it)) },
                onOpenDebt = { navigate(AccountDetail(it)) },
                onOpenTransfer = { navigate(TransactionEdit(it, EditorMode.TRANSFER)) },
                onSettle = { line, left, account ->
                    val debt = line.person?.account?.id
                    navigate(
                        TransactionNew(
                            kind = EditorMode.TRANSFER,
                            sourceAccountId = if (line.to == null) debt else account?.id,
                            destAccountId = if (line.to == null) account?.id else debt,
                            amount = left.toPlainString(),
                            eventId = key.id,
                        ),
                    )
                },
                onSplit = { navigate(EventSplit(key.id, it)) },
                onShares = { navigate(EventSplit(key.id, it, shares = true)) },
                onSplitWithAi = { navigate(EventSplit(key.id, ai = true)) },
            )
        }
        EventDetailScreen(actions, keyedViewModel<EventDetailViewModel.Factory, _, _>(key))
    }
    entry<EventPurchaseForm> { key ->
        EventPurchaseScreen(onBack = navigator::goBack, viewModel = keyedViewModel<EventPurchaseViewModel.Factory, _, _>(key))
    }
    entry<EventSplit> { key ->
        EventSplitScreen(
            openAi = key.ai,
            onBack = navigator::goBack,
            viewModel = keyedViewModel<EventSplitViewModel.Factory, _, _>(key),
            openShares = key.purchaseId.takeIf { key.shares },
        )
    }
}
