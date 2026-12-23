package com.yehor.finora.ui.events

import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.event.EventFixture.PLN
import com.yehor.finora.domain.event.EventFixture.account
import com.yehor.finora.domain.event.EventFixture.max
import com.yehor.finora.domain.event.EventFixture.vadym
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.operations.newPerson
import org.junit.Assert.assertEquals
import org.junit.Test

class EventCandidatesTest {
    private val olga = account(50, "Olga")
    private val debts = listOf(
        vadym.account!!, olga, account(51, "Gone", status = AccountStatus.ARCHIVED), account(52, "Card", AccountType.BANK),
    )
    private val kate = newPerson("Kate", PLN, emptyList())
    private val candidates = eventCandidates(listOf(vadym, max), debts, listOf(kate), PLN)

    @Test
    fun `people of the event, other debts and typed names, each once`() {
        assertEquals(listOf("Vadym", "Max", "Olga", "Kate"), candidates.map { it.name })
        assertEquals(listOf(EventParty.idOf(vadym), EventParty.idOf(max), 50L, kate.id), candidates.map { it.id })
        assertEquals(listOf(1L, 4L, null, null), candidates.map { it.draft.id })
        assertEquals(listOf(11L, null, 50L, null), candidates.map { it.draft.accountId })
    }

    @Test
    fun `a picker of one person lists the event and hides the others until they are typed`() {
        val data = AccountPickerData().listingOnly(setOf(EventParty.idOf(vadym), kate.id), candidates)
        assertEquals(setOf(EventParty.idOf(max), 50L), data.layout.settledIds)
    }
}
