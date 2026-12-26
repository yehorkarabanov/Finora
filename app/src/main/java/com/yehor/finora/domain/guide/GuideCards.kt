package com.yehor.finora.domain.guide

import java.time.LocalDate

/** What Nora can say on Home. One card at a time, each until it is followed or closed. */
enum class GuideCard(
    /** The chapter the card opens; null when it leads somewhere else. */
    val topic: GuideTopic? = null,
) {
    /** While there is no account, which has a card of its own: only a line that leads to the guide. Never closed. */
    NO_ACCOUNT,

    /** For somebody new who has an account and nothing in it yet: record the first expense. */
    FIRST_EXPENSE,

    /** For somebody new who has got that far: there is more, in the guide. */
    SEE_MORE,

    /** For somebody who used the app before the guide existed: it is there now. */
    INTRO,
    TIP_DEBTS(GuideTopic.DEBTS),
    TIP_GESTURES(GuideTopic.GESTURES),
}

/** What is known about the user's data. */
data class GuideFacts(val hasAccounts: Boolean, val hasDebts: Boolean, val operations: Int)

/** What the guide remembers on this phone. */
data class GuideProgress(
    /** Whether the app was empty when the guide first saw it; null until it has. */
    val newcomer: Boolean? = null,
    /** The welcome was finished or skipped. */
    val welcomed: Boolean = false,
    /** The table of contents was opened. */
    val guideOpened: Boolean = false,
    val openedTopics: Set<GuideTopic> = emptySet(),
    val closedCards: Set<GuideCard> = emptySet(),
    /** The day the last card was closed: the next one waits for another day. */
    val lastClosed: LocalDate? = null,
    val personality: NoraPersonality = NoraPersonality.CLASSIC,
    /** Offered on the page they are about, whether the reader followed or not. */
    val offeredTopics: Set<GuideTopic> = emptySet(),
    /** Nora is to keep her suggestions to herself: no offers on pages, no cards on Home. */
    val offersOff: Boolean = false,
)

object GuideCards {
    /** Enough operations to have found the usual way, and to want a faster one. */
    const val GESTURES_AFTER = 10

    /** The full-screen welcome: only for an empty app that has never shown it. */
    fun showsWelcome(progress: GuideProgress): Boolean = progress.newcomer == true && !progress.welcomed

    /** Whether the number of operations can still bring up a card: once it can't, nobody has to count them. */
    fun countsOperations(progress: GuideProgress): Boolean =
        progress.newcomer == true && !progress.offersOff && GuideCard.entries.any { it in AfterOperations && isPending(it, progress) }

    private val AfterOperations = setOf(GuideCard.SEE_MORE, GuideCard.TIP_GESTURES)

    /**
     * Whether Nora offers [topic] when the page it is about is opened: the first time only, and not to somebody who knows
     * the topic already or wants no offers.
     */
    fun offers(topic: GuideTopic, progress: GuideProgress): Boolean =
        topic.ready && !progress.offersOff && progress.newcomer != null && !showsWelcome(progress) && isNews(topic, progress)

    private fun isNews(topic: GuideTopic, progress: GuideProgress): Boolean =
        topic !in progress.openedTopics && topic !in progress.offeredTopics

    /** Not closed yet, and what it leads to was not opened or offered some other way. */
    private fun isPending(card: GuideCard, progress: GuideProgress): Boolean = when {
        card in progress.closedCards -> false
        card == GuideCard.SEE_MORE || card == GuideCard.INTRO -> !progress.guideOpened
        card.topic != null -> isNews(card.topic, progress)
        else -> true
    }

    /**
     * The card for Home, or null. Somebody new is led to the first expense and then to the guide; tips come later, one at
     * a time, never about a topic that was opened already. After a closed card nothing new comes up the same day.
     */
    fun pick(progress: GuideProgress, facts: GuideFacts, today: LocalDate): GuideCard? {
        val newcomer = progress.newcomer ?: return null
        if (showsWelcome(progress)) return null
        if (!facts.hasAccounts) return GuideCard.NO_ACCOUNT
        if (progress.offersOff || progress.lastClosed == today) return null
        val due = when {
            !newcomer -> listOf(GuideCard.INTRO)
            facts.operations == 0 -> listOf(GuideCard.FIRST_EXPENSE)
            else -> listOf(
                GuideCard.SEE_MORE,
                GuideCard.TIP_DEBTS.takeIf { facts.hasDebts },
                GuideCard.TIP_GESTURES.takeIf { facts.operations >= GESTURES_AFTER },
            )
        }
        return due.filterNotNull().firstOrNull { isPending(it, progress) }
    }
}
