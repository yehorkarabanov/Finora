package com.yehor.finora.data.capture

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.capture.PaymentPrefill
import com.yehor.finora.domain.capture.prefillFor
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.rate.ConversionResult
import com.yehor.finora.domain.rate.RateConverter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** What the transaction form needs from a suggestion. */
interface PaymentForms {
    /** Null when the suggestion is gone: added, turned down or too old. */
    suspend fun prefill(suggestionId: String): PaymentPrefill?

    /** The user saved the form as [operationId]: the suggestion is done, and their choice is remembered for the next one. */
    suspend fun onSaved(suggestionId: String, operationId: Long, accountId: Long, categoryId: Long?)

    /** The user turned it down in the form. */
    suspend fun onSkipped(suggestionId: String)

    /** For a form that has nothing to do with suggestions. */
    object None : PaymentForms {
        override suspend fun prefill(suggestionId: String): PaymentPrefill? = null
        override suspend fun onSaved(suggestionId: String, operationId: Long, accountId: Long, categoryId: Long?) = Unit
        override suspend fun onSkipped(suggestionId: String) = Unit
    }
}

class InboxPaymentForms @Inject constructor(
    private val inbox: PaymentInbox,
    private val memory: PaymentMemory,
    private val notifier: PaymentNotifier,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val transactions: TransactionRepository,
    private val rates: RateRepository,
    private val duplicates: PaymentDuplicates,
) : PaymentForms {

    override suspend fun prefill(suggestionId: String): PaymentPrefill? {
        val payment = inbox.find(suggestionId) ?: return null
        val converter = RateConverter(rates.observeTable().first(), System.currentTimeMillis())
        return prefillFor(
            payment = payment,
            accounts = accounts.getAccounts(),
            rememberedAccountId = memory.accountFor(payment),
            // It may have been deleted since.
            rememberedCategoryId = memory.categoryFor(payment)?.takeIf { id -> categories.observeAll().first().any { it.id == id } },
            lastUsedAccountId = transactions.defaultAccountId(),
            convert = { money, to -> converter.convertOrNull(money, to) },
        ).copy(alreadyRecorded = duplicates.found.first()[suggestionId])
    }

    override suspend fun onSaved(suggestionId: String, operationId: Long, accountId: Long, categoryId: Long?) {
        inbox.find(suggestionId)?.let { memory.learn(it, accountId, categoryId) }
        inbox.setSaved(suggestionId, operationId)
        notifier.cancel(suggestionId)
    }

    override suspend fun onSkipped(suggestionId: String) {
        inbox.setDecided(suggestionId)
        notifier.cancel(suggestionId)
    }

    private fun RateConverter.convertOrNull(money: Money, to: Currency): Money? = try {
        (convert(money, to) as? ConversionResult.Converted)?.let { Money(it.estimate.amountMinor, to) }
    } catch (_: MoneyOverflowException) {
        null
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface PaymentFormsModule {
    @Binds
    fun paymentForms(forms: InboxPaymentForms): PaymentForms
}
