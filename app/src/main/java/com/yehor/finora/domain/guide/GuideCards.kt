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
    TIP_BACKUP(GuideTopic.BACKUP),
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
)

object GuideCards {
    /** Enough operations to have found the usual way, and to want a faster one. */
    const val GESTURES_AFTER = 10

    /** Enough operations to be sorry about if the phone is lost. */
    const val BACKUP_AFTER = 30

    /** The full-screen welcome: only for an empty app that has never shown it. */
    fun showsWelcome(progress: GuideProgress): Boolean = progress.newcomer == true && !progress.welcomed

    /** Whether the number of operations can still bring up a card: once it can't, nobody has to count them. */
    fun countsOperations(progress: GuideProgress): Boolean =
        progress.newcomer == true && GuideCard.entries.any { it in AfterOperations && isPending(it, progress) }

    private val AfterOperations = setOf(GuideCard.SEE_MORE, GuideCard.TIP_GESTURES, GuideCard.TIP_BACKUP)

    /** Not closed yet, and what it leads to was not opened some other way. */
    private fun isPending(card: GuideCard, progress: GuideProgress): Boolean = when {
        card in progress.closedCards -> false
        card == GuideCard.SEE_MORE || card == GuideCard.INTRO -> !progress.guideOpened
        card.topic != null -> card.topic !in progress.openedTopics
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
        if (progress.lastClosed == today) return null
        val due = when {
            !newcomer -> listOf(GuideCard.INTRO)
            facts.operations == 0 -> listOf(GuideCard.FIRST_EXPENSE)
            else -> listOf(
                GuideCard.SEE_MORE,
                GuideCard.TIP_DEBTS.takeIf { facts.hasDebts },
                GuideCard.TIP_GESTURES.takeIf { facts.operations >= GESTURES_AFTER },
                GuideCard.TIP_BACKUP.takeIf { facts.operations >= BACKUP_AFTER && !GuideFeatures.GOOGLE_BACKUP },
            )
        }
        return due.filterNotNull().firstOrNull { isPending(it, progress) }
    }
}
