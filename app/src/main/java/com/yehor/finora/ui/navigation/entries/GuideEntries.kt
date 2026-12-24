package com.yehor.finora.ui.navigation.entries

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import com.yehor.finora.ui.guide.GuideCardActions
import com.yehor.finora.ui.guide.GuideChapterScreen
import com.yehor.finora.ui.guide.GuideHomeCard
import com.yehor.finora.ui.guide.GuideScreen
import com.yehor.finora.ui.guide.GuideViewModel
import com.yehor.finora.ui.guide.WelcomeEnd
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.navigation.AccountNew
import com.yehor.finora.ui.navigation.Categories
import com.yehor.finora.ui.navigation.Data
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
    GuideAction.SETTINGS -> navigate(Settings)
    GuideAction.DATA -> navigate(Data)
}

/** Nora's card for Home, or null while she has nothing to say. */
@Composable
internal fun homeGuideCard(navigate: (FinoraRoute) -> Unit, viewModel: GuideViewModel = hiltViewModel()): (@Composable () -> Unit)? {
    val shown = viewModel.homeCard.collectAsStateWithLifecycle().value ?: return null
    val actions = remember(navigate) {
        GuideCardActions(
            onAddAccount = { navigate(AccountNew) },
            onAddExpense = { navigate(TransactionNew(EditorMode.EXPENSE)) },
            onOpenGuide = { navigate(Guide) },
            onOpenTopic = { navigate(GuideChapterRoute(it)) },
        )
    }
    return { GuideHomeCard(shown, actions, viewModel::onCardClosed) }
}

/** What the reader chose on the welcome's last page. */
internal fun FinoraNavigator.leaveWelcome(end: WelcomeEnd) = when (end) {
    WelcomeEnd.LOOK_AROUND -> Unit
    WelcomeEnd.ADD_ACCOUNT -> navigate(AccountNew)
    WelcomeEnd.RESTORE -> navigate(Data)
}
