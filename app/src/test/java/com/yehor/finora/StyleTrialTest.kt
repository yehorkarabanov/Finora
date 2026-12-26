package com.yehor.finora

import com.yehor.finora.designsystem.theme.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Only a build made for a trial listens to the name of a look; every other build has the look it always had. */
class StyleTrialTest {

    @Test
    fun aTrialBuildTakesTheNamedStyle() = assertEquals(StyleId.NOTHING, startStyle("NOTHING", trial = true))

    @Test
    fun withoutAKnownNameItIsTheFirstLook() {
        for (name in listOf(null, "", "nothing", "OTHER")) assertEquals(name, StyleId.FINORA, startStyle(name, trial = true))
    }

    @Test
    fun anyOtherBuildIgnoresTheName() = assertEquals(StyleId.FINORA, startStyle("NOTHING", trial = false))

    @Test
    fun anOrdinaryBuildIsNotATrial() = assertFalse(BuildConfig.STYLE_TRIAL)
}
