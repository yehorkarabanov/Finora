package com.yehor.finora.ui.payments

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.data.capture.PaymentDuplicates
import com.yehor.finora.data.capture.PaymentInbox
import com.yehor.finora.data.capture.PaymentNotifier
import com.yehor.finora.UnusedFrankfurterClient
import com.yehor.finora.cancelAndJoinBlocking
import com.yehor.finora.data.db.FinoraDatabase
import com.yehor.finora.data.db.FinoraDatabaseCallback
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.OperationRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.testDefaultCategoryNames
import java.io.File
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The dot before a payment that the app has not shown yet. */
@RunWith(AndroidJUnit4::class)
class PaymentMarksTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "marks-inbox.json")
    private val inbox = PaymentInbox(file, { samplePayments().first().paidAt }, Dispatchers.IO)
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var db: FinoraDatabase
    private lateinit var transactions: TransactionRepository
    private var style by mutableStateOf(StyleId.NOTHING)
    private var opened by mutableStateOf<PaymentSuggestionsViewModel?>(null)

    private val phone = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java).addCallback(FinoraDatabaseCallback).build()
        val ops = OperationRepository(db)
        val accounts = AccountRepository(db, ops, appScope)
        val settings = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
        val categories = CategoryRepository(db, appScope, testDefaultCategoryNames())
        transactions = TransactionRepository(
            db, ops, accounts, categories, RateRepository(db, settings, UnusedFrankfurterClient, appScope) { 0L }, settings,
            EventRepository(db, ops, accounts, categories, appScope),
        )
        runBlocking { twoPayments() }
    }

    private suspend fun twoPayments() {
        file.delete()
        samplePayments().forEach { inbox.add(it) }
        inbox.setSeen(listOf("2"))
    }

    @After
    fun clean() {
        file.delete()
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    private fun viewModel() = PaymentSuggestionsViewModel(inbox, PaymentNotifier(context), PaymentDuplicates(inbox, transactions), appScope)

    private fun show() {
        opened = viewModel()
        rule.runOnUiThread { phone.lifecycle.currentState = Lifecycle.State.RESUMED }
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides phone) {
                PreviewTheme(dark = true, style = style) { opened?.let { PaymentSuggestionsScreen({}, {}, it) } }
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Zara")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun news() = rule.onAllNodes(hasContentDescription(context.getString(R.string.mark_new, "Biedronka"))).fetchSemanticsNodes().size
    private fun marked() = rule.onAllNodes(hasContentDescription(context.getString(R.string.mark_new, "Zara"))).fetchSemanticsNodes().size

    private fun waitForNews(count: Int) = rule.waitUntil(5_000) { news() == count }
    private fun leaveTheApp() = rule.runOnIdle { phone.lifecycle.currentState = Lifecycle.State.CREATED }
    private fun comeBack() = rule.runOnIdle { phone.lifecycle.currentState = Lifecycle.State.RESUMED }

    @Test
    fun aNewPaymentIsMarkedAndSaysSo() {
        show()
        waitForNews(1)
        assertEquals("the one seen before", 0, marked())
        rule.onNodeWithText("Zara").assertIsDisplayed()
    }

    @Test
    fun theMarkStaysWhileTheListIsOpen() {
        show()
        waitForNews(1)
        // Seen as soon as it is on the screen, so that Home counts it right when one returns.
        rule.waitUntil(5_000) { runBlocking { inbox.freshIds.first() }.isEmpty() }
        rule.waitForIdle()
        assertEquals(1, news())
    }

    /** The list stays where it was in its tab, with everything it remembers. */
    @Test
    fun comingBackToTheSameListItIsNotNewAnyMore() {
        show()
        waitForNews(1)
        leaveTheApp()
        rule.waitUntil(5_000) { runBlocking { inbox.freshIds.first() }.isEmpty() }
        comeBack()
        waitForNews(0)
    }

    @Test
    fun whatCameAndWasSeenElsewhereIsNotNewHere() {
        show()
        waitForNews(1)
        leaveTheApp()
        runBlocking {
            inbox.add(samplePayments().first().copy(id = "4", shop = "Costa", paidAt = samplePayments().first().paidAt - 3_600_000))
            inbox.setSeen(listOf("4"))
        }
        comeBack()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Costa")).fetchSemanticsNodes().isNotEmpty() }
        waitForNews(0)
        assertEquals(0, rule.onAllNodes(hasContentDescription(context.getString(R.string.mark_new, "Costa"))).fetchSemanticsNodes().size)
    }

    @Test
    fun whatComesWhileTheListIsOpenIsMarked() {
        show()
        waitForNews(1)
        runBlocking { inbox.add(samplePayments().first().copy(id = "4", shop = "Costa", paidAt = samplePayments().first().paidAt - 3_600_000)) }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasContentDescription(context.getString(R.string.mark_new, "Costa"))).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, news())
    }

    @Test
    fun afterwardsItIsGone() {
        show()
        rule.runOnIdle { opened = null }
        rule.waitUntil(5_000) { runBlocking { inbox.freshIds.first() }.isEmpty() }
        rule.runOnIdle { opened = viewModel() }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Biedronka")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, news())
    }

    /** The screen can be gone before the inbox has written anything. */
    @Test
    fun itIsSeenEvenIfTheScreenIsGoneAtOnce() {
        show()
        rule.runOnIdle {
            opened!!.viewModelScope.cancel()
            opened = null
        }
        rule.waitUntil(5_000) { runBlocking { inbox.freshIds.first() }.isEmpty() }
    }

    /** The app can be closed from here and never come back to this list. */
    @Test
    fun leavingTheAppCountsToo() {
        show()
        rule.runOnIdle { phone.lifecycle.currentState = Lifecycle.State.CREATED }
        rule.waitUntil(5_000) { runBlocking { inbox.freshIds.first() }.isEmpty() }
    }

    @Test
    fun nothingIsMarkedInFinora() {
        style = StyleId.FINORA
        show()
        rule.onNodeWithText("Biedronka").assertIsDisplayed()
        assertEquals(0, news())
    }
}
