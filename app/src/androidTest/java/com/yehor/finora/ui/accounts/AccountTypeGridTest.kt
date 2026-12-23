package com.yehor.finora.ui.accounts

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.AccountType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccountTypeGridTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var type by mutableStateOf(AccountType.BANK)

    /** The grid between the margins of a 320dp wide phone, or of a 360dp one for large text. */
    private fun show(width: Dp = 280.dp, fontScale: Float = 1f) = rule.setContent {
        PreviewTheme(dark = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                Box(Modifier.width(width)) { AccountTypeGrid(type, { type = it }) }
            }
        }
    }

    private fun tile(type: AccountType) = rule.onNodeWithText(rule.activity.getString(type.labelRes()))

    /** The number of tiles in every row, top to bottom. */
    private fun rows() = AccountType.entries.groupBy { tile(it).getUnclippedBoundsInRoot().top }.toSortedMap().values.map { it.size }

    @Test
    fun everyTypeIsOnScreenWithoutScrolling() {
        show()
        AccountType.entries.forEach { tile(it).assertIsDisplayed() }
        assertEquals(listOf(3, 3), rows())
    }

    @Test
    fun aTapSelectsOneType() {
        show()
        tile(AccountType.DEBT).performClick()
        rule.runOnIdle { assertEquals(AccountType.DEBT, type) }
        AccountType.entries.forEach { if (it == AccountType.DEBT) tile(it).assertIsSelected() else tile(it).assertIsNotSelected() }
    }

    @Test
    fun largeTextTakesFewerColumns() {
        show(width = 320.dp, fontScale = 2f)
        assertEquals(listOf(2, 2, 2), rows())
    }
}
