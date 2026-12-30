package com.yehor.finora.ui.analytics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.analytics.Measure
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.operation.TransactionFilter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccountWidgetsTest {
    @get:Rule
    val rule = createComposeRule()

    private val opened = mutableListOf<Measure>()
    private val listed = mutableListOf<TransactionFilter>()

    private fun show(state: AccountAnalyticsUiState, fontScale: Float = 1f) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            PreviewTheme(dark = false, StyleId.NOTHING) {
                Box(Modifier.requiredWidth(320.dp)) {
                    AccountAnalyticsContent(
                        state = state,
                        onBack = {},
                        onOpenTransaction = {},
                        onShowAll = { listed += it },
                        onSelectPeriod = {},
                        onCustomPeriod = { _, _ -> },
                        onShiftPeriod = {},
                        onOpenCategories = { opened += it },
                        onEnterCategory = {},
                        onBackCategories = {},
                        onCloseCategories = {},
                    )
                }
            }
        }
    }

    private fun tile(words: String): SemanticsNodeInteraction = rule.onNode(hasClickAction() and hasContentDescriptionInside(words))

    private fun hasContentDescriptionInside(words: String) =
        hasContentDescription(words, substring = true) or androidx.compose.ui.test.hasAnyDescendant(hasContentDescription(words, substring = true))

    @Test
    fun incomeAndExpensesOpenTheirCategories() {
        show(AccountSample.normal)
        tile("Income, ").performScrollTo().performClick()
        tile("Expenses, ").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf(Measure.INCOME, Measure.EXPENSE), opened) }
    }

    @Test
    fun transfersOpenTheirList() {
        show(AccountSample.normal)
        tile("Into this account").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf(setOf(OperationType.TRANSFER)), listed.map { it.types }) }
    }

    @Test
    fun withoutMovementThereIsOnlyTheBalance() {
        show(AccountSample.nothingMoved)
        rule.onNode(hasText("No change", substring = true)).assertExists()
        rule.onNode(hasContentDescriptionInside("Income, ") and hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun largeTextKeepsEveryPart() {
        show(AccountSample.normal, fontScale = 2f)
        listOf("Income, ", "Expenses, ", "Into this account", "Out of this account").forEach { tile(it).performScrollTo().assertExists() }
        rule.onNode(hasText("Where it went")).performScrollTo().assertExists()
    }
}
