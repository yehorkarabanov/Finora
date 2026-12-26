package com.yehor.finora.ui.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.guide.GuideRepository
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.guide.GuideCard
import com.yehor.finora.domain.guide.GuideCards
import com.yehor.finora.domain.guide.GuideFacts
import com.yehor.finora.domain.guide.GuideProgress
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality
import com.yehor.finora.domain.operation.TransactionFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the welcome does at launch. */
enum class WelcomeState {
    /** The very first launch: whether the app is empty is not known yet, so nothing is shown rather than flashed. */
    UNDECIDED,
    SHOWN,
    GONE,
}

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

    val personality: StateFlow<NoraPersonality> = guide.progress.map { it.personality }
        .stateIn(viewModelScope, SharingStarted.Eagerly, guide.progress.value.personality)

    /** The topics Nora may still offer on their pages. */
    val offers: StateFlow<Set<GuideTopic>> = guide.progress.map(::offersIn)
        .stateIn(viewModelScope, SharingStarted.Eagerly, offersIn(guide.progress.value))

    /** Whether she may offer anything at all: a switch in the guide. */
    val offersOn: StateFlow<Boolean> = guide.progress.map { !it.offersOff }
        .stateIn(viewModelScope, SharingStarted.Eagerly, !guide.progress.value.offersOff)

    /** The accounts that are debts: their pages have a chapter of their own. */
    val debts: StateFlow<Set<Long>> = accounts.observeAll()
        .map { all -> all.filter { it.account.type == AccountType.DEBT }.mapTo(mutableSetOf()) { it.account.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptySet())

    /** The card for Home, or null. Balances change with every operation, so the accounts are also the signal to count again. */
    val homeCard: StateFlow<GuideCard?> = combine(guide.progress, accounts.observeAll(), ::Pair)
        .mapLatest { (progress, all) ->
            val facts = GuideFacts(
                hasAccounts = all.isNotEmpty(),
                hasDebts = all.any { it.account.type == AccountType.DEBT },
                operations = if (GuideCards.countsOperations(progress)) transactions.count(TransactionFilter()) else Int.MAX_VALUE,
            )
            GuideCards.pick(progress, facts, LocalDate.now())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    fun onWelcomeDone() = guide.finishWelcome()

    fun onGuideOpened() = guide.openGuide()

    fun onPersonalityChosen(personality: NoraPersonality) = guide.choosePersonality(personality)

    fun onTopicOpened(topic: GuideTopic) = guide.openTopic(topic)

    fun onCardClosed(card: GuideCard) = guide.closeCard(card, LocalDate.now())

    fun onOfferClosed(topic: GuideTopic) = guide.closeOffer(topic)

    fun onOffersChanged(on: Boolean) = guide.setOffers(on)

    private fun offersIn(progress: GuideProgress): Set<GuideTopic> =
        GuideTopic.entries.filterTo(mutableSetOf()) { GuideCards.offers(it, progress) }

    private fun welcomeState(progress: GuideProgress): WelcomeState = when {
        progress.newcomer == null -> WelcomeState.UNDECIDED
        GuideCards.showsWelcome(progress) -> WelcomeState.SHOWN
        else -> WelcomeState.GONE
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
