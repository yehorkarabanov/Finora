package com.yehor.finora.data.guide

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.yehor.finora.domain.guide.GuideCard
import com.yehor.finora.domain.guide.GuideProgress
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Where [GuideRepository] keeps the progress. */
interface GuideStore {
    fun read(): GuideProgress
    fun write(progress: GuideProgress)
}

/**
 * What the guide has shown. It belongs to the phone, like the update check: no backup has it, and a restore or a data
 * wipe keeps it, so nobody is welcomed twice.
 */
private class PrefsGuideStore(context: Context) : GuideStore {
    private val prefs = context.getSharedPreferences("guide", Context.MODE_PRIVATE)

    override fun read() = GuideProgress(
        newcomer = if (prefs.contains(KEY_NEWCOMER)) prefs.getBoolean(KEY_NEWCOMER, false) else null,
        welcomed = prefs.getBoolean(KEY_WELCOMED, false),
        guideOpened = prefs.getBoolean(KEY_GUIDE_OPENED, false),
        openedTopics = prefs.names(KEY_OPENED_TOPICS, GuideTopic.entries),
        closedCards = prefs.names(KEY_CLOSED_CARDS, GuideCard.entries),
        lastClosed = prefs.getLong(KEY_LAST_CLOSED, NEVER).takeIf { it != NEVER }?.let(LocalDate::ofEpochDay),
        personality = prefs.getString(KEY_PERSONALITY, null).let { name -> NoraPersonality.entries.firstOrNull { it.name == name } }
            ?: NoraPersonality.CLASSIC,
        offeredTopics = prefs.names(KEY_OFFERED_TOPICS, GuideTopic.entries),
        offersOff = prefs.getBoolean(KEY_OFFERS_OFF, false),
    )

    override fun write(progress: GuideProgress) = prefs.edit {
        progress.newcomer?.let { putBoolean(KEY_NEWCOMER, it) }
        putBoolean(KEY_WELCOMED, progress.welcomed)
        putBoolean(KEY_GUIDE_OPENED, progress.guideOpened)
        putStringSet(KEY_OPENED_TOPICS, progress.openedTopics.mapTo(mutableSetOf()) { it.name })
        putStringSet(KEY_CLOSED_CARDS, progress.closedCards.mapTo(mutableSetOf()) { it.name })
        progress.lastClosed?.let { putLong(KEY_LAST_CLOSED, it.toEpochDay()) }
        putString(KEY_PERSONALITY, progress.personality.name)
        putStringSet(KEY_OFFERED_TOPICS, progress.offeredTopics.mapTo(mutableSetOf()) { it.name })
        putBoolean(KEY_OFFERS_OFF, progress.offersOff)
    }

    /** Names from another version of the app that mean nothing here are left out. */
    private fun <E : Enum<E>> SharedPreferences.names(key: String, all: List<E>): Set<E> {
        val names = getStringSet(key, null).orEmpty()
        return all.filterTo(mutableSetOf()) { it.name in names }
    }

    private companion object {
        const val KEY_NEWCOMER = "newcomer"
        const val KEY_WELCOMED = "welcomed"
        const val KEY_GUIDE_OPENED = "guide_opened"
        const val KEY_OPENED_TOPICS = "opened_topics"
        const val KEY_CLOSED_CARDS = "closed_cards"
        const val KEY_LAST_CLOSED = "last_closed"
        const val KEY_PERSONALITY = "personality"
        const val KEY_OFFERED_TOPICS = "offered_topics"
        const val KEY_OFFERS_OFF = "offers_off"
        const val NEVER = Long.MIN_VALUE
    }
}

/** What the guide has shown and what the user closed. See [GuideProgress]. */
@Singleton
class GuideRepository internal constructor(private val store: GuideStore) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(PrefsGuideStore(context))

    private val _progress = MutableStateFlow(store.read())
    val progress: StateFlow<GuideProgress> = _progress.asStateFlow()

    /** Decides once, at the first launch that has the guide, whether this is somebody new: later launches change nothing. */
    fun meet(hasAccounts: Boolean) = change { if (it.newcomer == null) it.copy(newcomer = !hasAccounts) else it }

    fun finishWelcome() = change { it.copy(welcomed = true) }

    fun openGuide() = change { it.copy(guideOpened = true) }

    fun openTopic(topic: GuideTopic) = change { it.copy(openedTopics = it.openedTopics + topic) }

    fun choosePersonality(personality: NoraPersonality) = change { it.copy(personality = personality) }

    fun closeCard(card: GuideCard, today: LocalDate) =
        change { it.copy(closedCards = it.closedCards + card, lastClosed = today) }

    /** [topic] was offered on its page: it won't be again. */
    fun markOffered(topic: GuideTopic) = change { it.copy(offeredTopics = it.offeredTopics + topic) }

    fun setOffers(on: Boolean) = change { it.copy(offersOff = !on) }

    private fun change(transform: (GuideProgress) -> GuideProgress) {
        _progress.update(transform)
        store.write(_progress.value)
    }
}
