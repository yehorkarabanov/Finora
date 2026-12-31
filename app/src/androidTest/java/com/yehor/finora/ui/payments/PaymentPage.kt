package com.yehor.finora.ui.payments

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.UnusedFrankfurterClient
import com.yehor.finora.cancelAndJoinBlocking
import com.yehor.finora.data.capture.PaymentDuplicates
import com.yehor.finora.data.capture.PaymentInbox
import com.yehor.finora.data.capture.PaymentNotifier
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
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.testDefaultCategoryNames
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/** The page of waiting payments over a real inbox in a file of its own. */
class PaymentPage(private val payments: List<PaymentSuggestion>, private val seen: List<String> = emptyList()) : ExternalResource() {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "test-inbox.json")
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var db: FinoraDatabase
    private lateinit var transactions: TransactionRepository
    lateinit var inbox: PaymentInbox
        private set

    var opened by mutableStateOf<PaymentSuggestionsViewModel?>(null)
    val added = mutableListOf<String>()

    class Phone : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    val phone = Phone()

    override fun before() {
        db = Room.inMemoryDatabaseBuilder(context, FinoraDatabase::class.java).addCallback(FinoraDatabaseCallback).build()
        val ops = OperationRepository(db)
        val accounts = AccountRepository(db, ops, appScope)
        val settings = SettingsRepository(db.appSettingDao(), db.accountDao(), appScope, context)
        val categories = CategoryRepository(db, appScope, testDefaultCategoryNames())
        transactions = TransactionRepository(
            db, ops, accounts, categories, RateRepository(db, settings, UnusedFrankfurterClient, appScope) { 0L }, settings,
            EventRepository(db, ops, accounts, categories, appScope),
        )
        file.delete()
        inbox = PaymentInbox(file, { samplePayments().first().paidAt }, Dispatchers.IO)
        runBlocking {
            payments.forEach { inbox.add(it) }
            inbox.setSeen(seen)
        }
    }

    override fun after() {
        file.delete()
        appScope.cancelAndJoinBlocking()
        db.close()
    }

    fun viewModel() = PaymentSuggestionsViewModel(inbox, PaymentNotifier(context), PaymentDuplicates(inbox, transactions), appScope)

    fun show(rule: ComposeContentTestRule, style: StyleId = StyleId.NOTHING) {
        opened = viewModel()
        rule.runOnUiThread { phone.lifecycle.currentState = Lifecycle.State.RESUMED }
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides phone) {
                PreviewTheme(dark = true, style = style) { opened?.let { PaymentSuggestionsScreen({}, { added += it.id }, it) } }
            }
        }
    }

    fun add(payment: PaymentSuggestion) = runBlocking { inbox.add(payment) }
    fun waiting(): List<String> = runBlocking { inbox.pending.first() }.map { it.id }
    fun fresh(): Set<String> = runBlocking { inbox.freshIds.first() }
}
