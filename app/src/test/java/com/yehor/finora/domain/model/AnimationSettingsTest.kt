package com.yehor.finora.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AnimationSettingsTest {
    private val all = AnimationSettings(Animations.ALL, fewerBelow = 20)

    @Test
    fun `they become fewer below the level, not at it`() {
        assertEquals(Animations.ALL, all.shownWith(Battery(20)))
        assertEquals(Animations.FEWER, all.shownWith(Battery(19)))
        assertEquals(Animations.ALL, all.shownWith(Battery(level = null)))
    }

    @Test
    fun `saving power counts as a low battery`() = assertEquals(Animations.FEWER, all.shownWith(Battery(90, isSaving = true)))

    @Test
    fun `with level 0 the battery does not matter`() =
        assertEquals(Animations.ALL, all.copy(fewerBelow = 0).shownWith(Battery(1, isSaving = true)))

    @Test
    fun `what was chosen is never made more`() {
        assertEquals(Animations.OFF, all.copy(choice = Animations.OFF).shownWith(Battery(5)))
        assertEquals(Animations.FEWER, all.copy(choice = Animations.FEWER).shownWith(Battery(100)))
    }

    @Test
    fun `what cannot be read is the default`() {
        assertEquals(Animations.ALL, Animations.fromStorage(null))
        assertEquals(Animations.ALL, Animations.fromStorage("many"))
        listOf(null, "", "-5", "51", "x").forEach { assertEquals(it, 20, AnimationSettings.levelFromStorage(it)) }
        assertEquals(0, AnimationSettings.levelFromStorage("0"))
    }
}
