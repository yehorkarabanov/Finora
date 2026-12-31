package com.yehor.finora.ui.navigation.entries

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import com.yehor.finora.designsystem.component.guide.LocalNoraPersonality
import com.yehor.finora.domain.guide.NoraPersonality
import com.yehor.finora.ui.guide.GuideCardActions
import com.yehor.finora.ui.guide.GuideChapterScreen
import com.yehor.finora.ui.guide.GuideHomeSlot
import com.yehor.finora.ui.guide.GuideScreen
import com.yehor.finora.ui.guide.GuideViewModel
import com.yehor.finora.ui.guide.GuideWelcome
import com.yehor.finora.ui.guide.WelcomeEnd
import com.yehor.finora.ui.guide.WelcomeState
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.navigation.AccountNew
import com.yehor.finora.ui.navigation.Categories
import com.yehor.finora.ui.navigation.Data
import com.yehor.finora.ui.navigation.Events
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.Guide
import com.yehor.finora.ui.navigation.GuideChapterRoute
import com.yehor.finora.ui.navigation.Recurring
import com.yehor.finora.ui.navigation.Settings
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.navigation.rememberNavigate
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.settings.StyleSwitcher

/** The guide: its table of contents and its chapters. */
fun EntryProviderScope<FinoraRoute>.guideEntries(navigator: FinoraNavigator) {
    entry<Guide> {
        val navigate = rememberNavigate(navigator)
        GuideScreen(onBack = navigator::goBack, onOpenTopic = { navigate(GuideChapterRoute(it)) })
    }
    entry<GuideChapterRoute> { key ->
        GuideChapterScreen(
            topic = key.topic,
            onBack = navigator::goBack,
            onNextTopic = { navigator.replaceTop(GuideChapterRoute(it)) },
            onAction = navigator::tryOut,
        )
    }
}

/** Leaves the chapter for the real thing. A form or a screen opens on top of it, so "back" returns to Nora. */
private fun FinoraNavigator.tryOut(action: GuideAction) = when (action) {
    GuideAction.ADD_ACCOUNT -> navigate(AccountNew)
    GuideAction.ADD_EXPENSE -> navigate(TransactionNew(EditorMode.EXPENSE))
    GuideAction.ADD_TRANSFER -> navigate(TransactionNew(EditorMode.TRANSFER))
    GuideAction.HISTORY -> selectTab(Tab.TRANSACTIONS)
    GuideAction.ACCOUNTS -> selectTab(Tab.ACCOUNTS)
    GuideAction.STATISTICS -> selectTab(Tab.STATISTICS)
    GuideAction.CATEGORIES -> navigate(Categories)
    GuideAction.RECURRING -> navigate(Recurring)
    GuideAction.EVENTS -> navigate(Events)
    GuideAction.SETTINGS -> navigate(Settings)
    GuideAction.DATA -> navigate(Data)
}

/** Nora's place on Home: a card when she has something to say, or a way to the guide while there is no account. */
@Composable
internal fun HomeGuide(navigate: (FinoraRoute) -> Unit, viewModel: GuideViewModel = hiltViewModel()) {
    val card by viewModel.homeCard.collectAsStateWithLifecycle()
    val actions = remember(navigate) {
        GuideCardActions(
            onAddExpense = { navigate(TransactionNew(EditorMode.EXPENSE)) },
            onOpenGuide = { navigate(Guide) },
            onOpenTopic = { navigate(GuideChapterRoute(it)) },
        )
    }
    GuideHomeSlot(card, actions, viewModel::onCardClosed)
}

/** The first-launch welcome over the shell. */
@Stable
internal class WelcomeHost(
    private val state: State<WelcomeState>,
    private val personality: State<NoraPersonality>,
    private val onChoosePersonality: (NoraPersonality) -> Unit,
    private val onEnd: (WelcomeEnd) -> Unit,
) {
    /** For the whole shell: Nora is the same everywhere. */
    val nora: ProvidedValue<NoraPersonality> get() = LocalNoraPersonality provides personality.value

    /** For what the welcome covers: a screen reader must not find it underneath. */
    val coversBelow: Modifier get() = if (state.value == WelcomeState.GONE) Modifier else Modifier.clearAndSetSemantics {}

    @Composable
    fun Content() = GuideWelcome(state.value, onEnd, onChoosePersonality) { StyleSwitcher() }
}

@Composable
internal fun rememberWelcomeHost(navigator: FinoraNavigator, viewModel: GuideViewModel = hiltViewModel()): WelcomeHost {
    val state = viewModel.welcome.collectAsStateWithLifecycle()
    val personality = viewModel.personality.collectAsStateWithLifecycle()
    return remember(navigator, viewModel, state, personality) {
        WelcomeHost(state, personality, viewModel::onPersonalityChosen) { end ->
            viewModel.onWelcomeDone()
            when (end) {
                WelcomeEnd.LOOK_AROUND -> Unit
                WelcomeEnd.ADD_ACCOUNT -> navigator.navigate(AccountNew)
                WelcomeEnd.RESTORE -> navigator.navigate(Data)
            }
        }
    }
}
