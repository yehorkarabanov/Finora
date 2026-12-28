package com.yehor.finora.ui.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.UnusedFrankfurterClient
import com.yehor.finora.cancelAndJoinBlocking
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.AnalyticsRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.testDefaultCategoryNames
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The real tab over a real database: "Show now" is gone after leaving the tab, "By default" stays. */
class ShowNowUntilTabLeftTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var db: FinoraDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var viewModel: AccountsViewModel
    private var tabVisit by mutableIntStateOf(1)

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java).addCallback(FinoraDatabaseCallback).build()
        val accounts = AccountRepository(db, OperationRepository(db), appScope)
        runBlocking {
            accounts.create("Main card", "PLN", "BANK", null, null, null, openingMinor = 300_000, openingDate = null)
            accounts.create("Broker", "PLN", "INVESTMENT", null, null, null, openingMinor = 50_000, openingDate = null)
        }
        val settings = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
        viewModel = AccountsViewModel(
            accounts,
            RateRepository(db, settings, UnusedFrankfurterClient, appScope) { 0L },
            settings,
            AnalyticsRepository(db, CategoryRepository(db, appScope, testDefaultCategoryNames())),
        )
        rule.setContent {
            PreviewTheme(dark = false) {
                AccountsScreen(onOpen = {}, onAdd = {}, onAddTransfer = {}, onRestoreBackup = {}, tabVisit = tabVisit, viewModel = viewModel)
            }
        }
    }

    @After
    fun tearDown() {
        // The view model keeps reading the database for a while after the screen is gone.
        viewModel.viewModelScope.cancelAndJoinBlocking()
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    private fun waitFor(text: String) =
        rule.waitUntil(5_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun countInvestments(button: String) {
        waitFor("3\u00A0000.00")
        // The total, above the bank's row with the same amount.
        rule.onAllNodesWithText("3\u00A0000.00", substring = true)[0].performClick()
        rule.onNodeWithText("Investments").performScrollTo().performClick()
        rule.onNodeWithText(button).performScrollTo().performClick()
        waitFor("3\u00A0500.00")
    }

    @Test
    fun showNowEndsWithTheVisit() {
        countInvestments("Show now")
        waitFor("Shown temporarily")
        tabVisit = 3
        waitFor("Not included: Investments 500")
        rule.onNodeWithText("3\u00A0500.00", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Shown temporarily").assertDoesNotExist()
    }

    @Test
    fun byDefaultOutlivesTheVisit() {
        countInvestments("By default")
        tabVisit = 3
        rule.waitForIdle()
        rule.onNodeWithText("3\u00A0500.00", substring = true).assertExists()
        rule.onNodeWithText("2 accounts").assertExists()
    }
}
