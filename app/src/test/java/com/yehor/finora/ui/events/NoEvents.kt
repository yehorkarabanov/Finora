package com.yehor.finora.ui.events

import com.yehor.finora.data.repo.EventRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf

/** An owner who has no events. */
fun noEvents(): EventRepository = mockk {
    every { observeAll() } returns flowOf(emptyList())
    coEvery { eventOf(any()) } returns null
}
