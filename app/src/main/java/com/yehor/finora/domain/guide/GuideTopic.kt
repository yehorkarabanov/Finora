package com.yehor.finora.domain.guide

/** The parts of the guide's table of contents, in order. */
enum class GuideSection { START, DAILY, PEOPLE, FIGURES, SHORTCUTS, DATA }

/**
 * Everything the guide can explain, in reading order. The names are stored (which topics were opened), so they never
 * change.
 *
 * A topic about a feature that is not in the app yet has [ready] = false: it is written, tested and left out of the
 * guide. When the feature lands, make it `true`; `GuideFeaturesTest` lists what else to check.
 */
enum class GuideTopic(val section: GuideSection, val ready: Boolean = true) {
    TOUR(GuideSection.START),
    ACCOUNTS(GuideSection.START),
    EXPENSE(GuideSection.DAILY),
    TRANSFER(GuideSection.DAILY),
    HISTORY(GuideSection.DAILY),
    SEVERAL_ACCOUNTS(GuideSection.DAILY, ready = GuideFeatures.SEVERAL_ACCOUNTS),
    PAYMENTS(GuideSection.DAILY, ready = GuideFeatures.PAYMENTS),
    DEBTS(GuideSection.PEOPLE),
    SPLIT(GuideSection.PEOPLE),
    EVENTS(GuideSection.PEOPLE, ready = GuideFeatures.EVENTS),
    CATEGORIES_AND_TAGS(GuideSection.FIGURES),
    STATISTICS(GuideSection.FIGURES),
    RECURRING(GuideSection.FIGURES),
    CURRENCIES(GuideSection.FIGURES),
    GESTURES(GuideSection.SHORTCUTS),
    BACKUP(GuideSection.DATA),
    GOOGLE_BACKUP(GuideSection.DATA, ready = GuideFeatures.GOOGLE_BACKUP),
    APP_LOCK(GuideSection.DATA, ready = GuideFeatures.APP_LOCK),
    ;

    companion object {
        /** The table of contents. */
        val shown: List<GuideTopic> = entries.filter { it.ready }

        /** The topic to offer after [topic]; null after the last one. */
        fun after(topic: GuideTopic): GuideTopic? = shown.getOrNull(shown.indexOf(topic) + 1)
    }
}

/**
 * Chapters written ahead of their feature. Each switch goes with one open pull request; once it is merged, set the
 * switch to `true` and the chapter appears. Nothing else in the guide has to change.
 */
object GuideFeatures {
    /** Payments from several accounts, #125. */
    const val SEVERAL_ACCOUNTS = false

    /** Shared events, #120. */
    const val EVENTS = false

    /** Google backup, #123. Also changes what the welcome and the backup chapter say about where the data is. */
    const val GOOGLE_BACKUP = false

    /** App lock, #124. */
    const val APP_LOCK = false

    /** A payment by phone offered as an expense, #126. */
    const val PAYMENTS = false
}
