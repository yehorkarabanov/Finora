package com.yehor.finora.data.guide

import com.yehor.finora.domain.guide.GuideCard
import com.yehor.finora.domain.guide.GuideProgress
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class GuideRepositoryTest {

    private class MemoryStore(var saved: GuideProgress = GuideProgress()) : GuideStore {
        override fun read() = saved
        override fun write(progress: GuideProgress) {
            saved = progress
        }
    }

    private val store = MemoryStore()
    private val repository = GuideRepository(store)

    @Test
    fun `who the user is gets decided once`() {
        repository.meet(hasAccounts = false)
        repository.meet(hasAccounts = true)
        assertEquals(true, store.saved.newcomer)
    }

    @Test
    fun `somebody with accounts is not new`() {
        repository.meet(hasAccounts = true)
        assertEquals(false, repository.progress.value.newcomer)
    }

    @Test
    fun `everything shown or closed is kept for the next launch`() {
        val today = LocalDate.of(2026, 12, 24)
        repository.meet(hasAccounts = false)
        repository.finishWelcome()
        repository.openGuide()
        repository.openTopic(GuideTopic.DEBTS)
        repository.closeCard(GuideCard.FIRST_EXPENSE, today)
        repository.choosePersonality(NoraPersonality.TSUNDERE)
        repository.markOffered(GuideTopic.HISTORY)
        repository.setOffers(false)
        val expected = GuideProgress(
            newcomer = true,
            welcomed = true,
            guideOpened = true,
            openedTopics = setOf(GuideTopic.DEBTS),
            closedCards = setOf(GuideCard.FIRST_EXPENSE),
            lastClosed = today,
            personality = NoraPersonality.TSUNDERE,
            offeredTopics = setOf(GuideTopic.HISTORY),
            offersOff = true,
        )
        assertEquals(expected, repository.progress.value)
        assertEquals(expected, GuideRepository(store).progress.value)
    }
}
