package com.yehor.finora.data.capture

import android.content.Context
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.capture.isSamePayment
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Payments the user has not decided about yet, in a small file: they are not records, so they are not in the database,
 * its backups or the export. Decided ones stay too, only to recognize the same payment when it is reported again.
 */
@Singleton
class PaymentInbox internal constructor(
    private val file: File,
    private val now: () -> Long,
    private val io: CoroutineDispatcher,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(fileIn(context), System::currentTimeMillis, Dispatchers.IO)

    @Serializable
    private data class Entry(
        val id: String,
        val source: String,
        val amountMinor: Long,
        val currency: String,
        val shop: String,
        val card: String? = null,
        val income: Boolean = false,
        val paidAt: Long,
        val decided: Boolean = false,
        /** The app itself has shown it, so it does not pop up again. */
        val seen: Boolean = false,
        /** The operation it was saved as. */
        val operationId: Long? = null,
    ) {
        /** Null for a currency this version does not know. */
        fun toSuggestion(): PaymentSuggestion? = CurrencyRegistry.findOrNull(currency)?.let {
            PaymentSuggestion(
                id, source, Money(amountMinor, it), shop, card, if (income) TransactionKind.INCOME else TransactionKind.EXPENSE, paidAt,
            )
        }
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val entries = MutableStateFlow<List<Entry>?>(null)

    /** Everything that waits for a decision, newest first. */
    val pending: Flow<List<PaymentSuggestion>> = observe { true }

    /** The part of [pending] that the app has not shown yet. */
    val fresh: Flow<List<PaymentSuggestion>> = observe { !it.seen }

    /** Ids of the [pending] payments that the app has not shown yet. */
    val freshIds: Flow<Set<String>> = observeEntries { list -> list.filter { !it.seen }.pending().map { it.id }.toSet() }

    /** The operations that were made from payments. */
    val savedOperations: Flow<Set<Long>> = observeEntries { list -> list.mapNotNull { it.operationId }.toSet() }

    private fun observe(filter: (Entry) -> Boolean): Flow<List<PaymentSuggestion>> = observeEntries { it.filter(filter).pending() }

    private fun <T> observeEntries(transform: (List<Entry>) -> T): Flow<T> = flow {
        mutex.withLock { load() }
        emitAll(entries.filterNotNull().map(transform).distinctUntilChanged())
    }

    suspend fun find(id: String): PaymentSuggestion? = mutex.withLock { load().pending().firstOrNull { it.id == id } }

    /** False when it is a payment that was already reported. */
    suspend fun add(payment: PaymentSuggestion): Boolean = change { list ->
        if (list.any { entry -> entry.toSuggestion()?.let { isSamePayment(it, payment) } == true }) {
            null
        } else {
            list + Entry(
                payment.id, payment.sourceId, payment.amount.amountMinor, payment.amount.currency.code, payment.shop, payment.card,
                payment.kind == TransactionKind.INCOME, payment.paidAt,
            )
        }
    }

    /** Added as [operationId]. */
    suspend fun setSaved(id: String, operationId: Long) {
        change { list -> list.map { if (it.id == id) it.copy(decided = true, operationId = operationId) else it } }
    }

    /** Turned down; [decided] = false takes it back. */
    suspend fun setDecided(id: String, decided: Boolean = true) {
        change { list -> list.map { if (it.id == id) it.copy(decided = decided) else it } }
    }

    suspend fun setSeen(ids: Collection<String>) {
        change { list -> list.map { if (it.id in ids) it.copy(seen = true) else it }.takeIf { it != list } }
    }

    private suspend fun change(block: (List<Entry>) -> List<Entry>?): Boolean = mutex.withLock {
        val changed = block(load()) ?: return false
        // The screen that asked may close at once; the file and the list must not part ways.
        withContext(NonCancellable) {
            withContext(io) { write(changed) }
            entries.value = changed
        }
        true
    }

    private fun List<Entry>.pending(): List<PaymentSuggestion> =
        filter { !it.decided && it.fresh() }.mapNotNull { it.toSuggestion() }.sortedByDescending { it.paidAt }

    private fun Entry.fresh(): Boolean = now() - paidAt < KEEP_MS

    private suspend fun load(): List<Entry> {
        val loaded = entries.value ?: withContext(io) {
            // An unreadable file loses suggestions, never transactions.
            if (file.exists()) runCatching { json.decodeFromString<List<Entry>>(file.readText()) }.getOrDefault(emptyList()) else emptyList()
        }
        return loaded.filter { it.fresh() }.also { entries.value = it }
    }

    private fun write(list: List<Entry>) {
        file.parentFile?.mkdirs()
        val next = File(file.path + ".tmp")
        next.writeText(json.encodeToString(list))
        if (!next.renameTo(file)) {
            // Windows, where the unit tests run, does not replace an existing file.
            file.delete()
            next.renameTo(file)
        }
    }

    companion object {
        private val KEEP_MS = TimeUnit.DAYS.toMillis(30)

        private fun fileIn(context: Context) = File(context.filesDir, "payment-inbox.json")

        /** "Delete all data"; the process restarts right after it. */
        fun delete(context: Context) {
            fileIn(context).delete()
        }
    }
}
