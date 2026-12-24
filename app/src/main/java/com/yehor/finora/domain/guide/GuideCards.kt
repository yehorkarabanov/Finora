package com.yehor.finora.domain.guide

import java.time.LocalDate

/** What Nora can say on Home. One card at a time, each until it is closed or followed. */
enum class GuideCard(
    /** What the card opens; null for the first steps, which have an action of their own. */
    val topic: GuideTopic?,
) {
    /** For somebody new: add an account, record an expense, see what else there is. */
    FIRST_STEPS(null),

    /** For somebody who used the app before the guide existed: it is there now. */
    INTRO(null),
    TIP_DEBTS(GuideTopic.DEBTS),
    TIP_GESTURES(GuideTopic.GESTURES),
    TIP_BACKUP(GuideTopic.BACKUP),
}

/** One of the [GuideCard.FIRST_STEPS]. */
enum class FirstStep { ACCOUNT, OPERATION, GUIDE }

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
)

object GuideCards {
    /** Enough operations to have found the usual way, and to want a faster one. */
    const val GESTURES_AFTER = 10

    /** Enough operations to be sorry about if the phone is lost. */
    const val BACKUP_AFTER = 30

    /** The full-screen welcome: only for an empty app that has never shown it. */
    fun showsWelcome(progress: GuideProgress): Boolean = progress.newcomer == true && !progress.welcomed

    fun doneSteps(progress: GuideProgress, facts: GuideFacts): Set<FirstStep> = buildSet {
        if (facts.hasAccounts) add(FirstStep.ACCOUNT)
        if (facts.operations > 0) add(FirstStep.OPERATION)
        if (progress.guideOpened) add(FirstStep.GUIDE)
    }

    /** The card for Home, or null. A tip never shows for a topic that was opened already, nor on the day a card was closed. */
    fun pick(progress: GuideProgress, facts: GuideFacts, today: LocalDate): GuideCard? {
        val newcomer = progress.newcomer ?: return null
        // An empty Home has its own card about the first account.
        if (!facts.hasAccounts || showsWelcome(progress)) return null
        if (newcomer && isOpen(GuideCard.FIRST_STEPS, progress) && doneSteps(progress, facts).size < FirstStep.entries.size) {
            return GuideCard.FIRST_STEPS
        }
        if (!newcomer) return GuideCard.INTRO.takeIf { isOpen(it, progress) && !progress.guideOpened }
        if (progress.lastClosed == today) return null
        return listOfNotNull(
            GuideCard.TIP_DEBTS.takeIf { facts.hasDebts },
            GuideCard.TIP_GESTURES.takeIf { facts.operations >= GESTURES_AFTER },
            GuideCard.TIP_BACKUP.takeIf { facts.operations >= BACKUP_AFTER && !GuideFeatures.GOOGLE_BACKUP },
        ).firstOrNull { isOpen(it, progress) && it.topic !in progress.openedTopics }
    }

    private fun isOpen(card: GuideCard, progress: GuideProgress) = card !in progress.closedCards
}
