package com.yehor.finora.ui.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.guide.GuideRepository
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.guide.FirstStep
import com.yehor.finora.domain.guide.GuideCard
import com.yehor.finora.domain.guide.GuideCards
import com.yehor.finora.domain.guide.GuideFacts
import com.yehor.finora.domain.guide.GuideProgress
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.operation.TransactionFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the welcome does at launch. */
enum class WelcomeState {
    /** The very first launch: whether the app is empty is not known yet, so nothing is shown rather than flashed. */
    UNDECIDED,
    SHOWN,
    GONE,
}

/** A card on Home; [doneSteps] matters for [GuideCard.FIRST_STEPS] only. */
data class HomeGuideCard(val card: GuideCard, val doneSteps: Set<FirstStep> = emptySet())

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GuideViewModel @Inject constructor(
    private val guide: GuideRepository,
    accounts: AccountRepository,
    transactions: TransactionRepository,
) : ViewModel() {

    init {
        if (guide.progress.value.newcomer == null) {
            viewModelScope.launch { guide.meet(hasAccounts = accounts.observeAll().first().isNotEmpty()) }
        }
    }

    val welcome: StateFlow<WelcomeState> = guide.progress.map(::welcomeState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, welcomeState(guide.progress.value))

    val openedTopics: StateFlow<Set<GuideTopic>> = guide.progress.map { it.openedTopics }
        .stateIn(viewModelScope, SharingStarted.Eagerly, guide.progress.value.openedTopics)

    /** The card for Home, or null. The operations are only looked at while there may still be a card to show. */
    val homeCard: StateFlow<HomeGuideCard?> = guide.progress
        .map { it.closedCards.size < GuideCard.entries.size }
        .distinctUntilChanged()
        .flatMapLatest { mayShow ->
            if (!mayShow) return@flatMapLatest flowOf(null)
            combine(
                guide.progress,
                accounts.observeAll(),
                transactions.observeRecent(TransactionFilter(), GuideCards.BACKUP_AFTER),
            ) { progress, all, recent ->
                val facts = GuideFacts(
                    hasAccounts = all.isNotEmpty(),
                    hasDebts = all.any { it.account.type == AccountType.DEBT },
                    operations = recent.size,
                )
                GuideCards.pick(progress, facts, LocalDate.now())
                    ?.let { HomeGuideCard(it, GuideCards.doneSteps(progress, facts)) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    fun onWelcomeDone() = guide.finishWelcome()

    fun onGuideOpened() = guide.openGuide()

    fun onTopicOpened(topic: GuideTopic) = guide.openTopic(topic)

    fun onCardClosed(card: GuideCard) = guide.closeCard(card, LocalDate.now())

    private fun welcomeState(progress: GuideProgress): WelcomeState = when {
        progress.newcomer == null -> WelcomeState.UNDECIDED
        GuideCards.showsWelcome(progress) -> WelcomeState.SHOWN
        else -> WelcomeState.GONE
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
