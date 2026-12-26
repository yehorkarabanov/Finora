package com.yehor.finora.ui.navigation

import androidx.navigation3.runtime.NavKey
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.operations.EditorMode
import kotlinx.serialization.Serializable

/**
 * Every screen of the app. Keys are `@Serializable` so a back stack survives process death.
 * Filters travel as [com.yehor.finora.domain.operation.FilterCodec] strings: `domain` stays free of
 * serialization annotations.
 */
@Serializable
sealed interface FinoraRoute : NavKey {
    /** Full-screen forms with their own bottom CTA hide the bottom bar. */
    val showsBottomBar: Boolean get() = true
}

/** Tab roots. */
@Serializable sealed interface TabRoot : FinoraRoute

@Serializable data object DashboardRoute : TabRoot

@Serializable data object TransactionsRoute : TabRoot

@Serializable data object AccountsRoute : TabRoot

@Serializable data object StatisticsRoute : TabRoot

// Presets: the same screen as a tab root, opened as a sub-screen. Factories live in PresetRoutes.kt.

/** [filter] defaults to "" so Nav 2 makes it a query argument: an empty path segment would not match. */
@Serializable
data class TransactionsPreset(val filter: String = "") : FinoraRoute {
    companion object
}

@Serializable
data class StatisticsPreset(
    val tab: StatsTab,
    val tagId: Long? = null,
    val period: String? = null,
) : FinoraRoute

// Transaction form: one editor for Expense / Income / Transfer; `kind` picks the tab.

@Serializable
data class TransactionNew(
    val kind: EditorMode = EditorMode.EXPENSE,
    val duplicateOf: Long? = null,
    val sourceAccountId: Long? = null,
    /** The expense is a purchase of this event, or the transfer settles a part of it. */
    val eventId: Long? = null,
    /** A payment from a notification to fill the form in from. */
    val suggestionId: String? = null,
    /** For a transfer: where the money goes, and how much in major units. */
    val destAccountId: Long? = null,
    val amount: String? = null,
) : FinoraRoute {
    override val showsBottomBar: Boolean get() = false
}

/** Keeps the bottom bar: it is drawn as an overlay over the screen it was opened from. */
@Serializable
data class TransactionEdit(val id: Long, val kind: EditorMode? = null) : FinoraRoute

// Accounts.

/** The account form: [AccountNew] or [AccountEdit]. */
@Serializable sealed interface AccountForm : FinoraRoute

@Serializable
data object AccountNew : AccountForm {
    override val showsBottomBar: Boolean get() = false
}

@Serializable data class AccountDetail(val id: Long) : FinoraRoute

@Serializable
data class AccountEdit(val id: Long) : AccountForm {
    override val showsBottomBar: Boolean get() = false
}

@Serializable data class AccountAnalytics(val accountId: Long, val period: String? = null) : FinoraRoute

// "More" screens.

@Serializable data object Categories : FinoraRoute

/** The category form: [CategoryNew] or [CategoryEdit]. */
@Serializable sealed interface CategoryForm : FinoraRoute

/** [returnResult]: the opener (the transaction form) wants the created category back. */
@Serializable
data class CategoryNew(
    val type: CategoryType,
    val parentId: Long? = null,
    val returnResult: Boolean = false,
) : CategoryForm {
    override val showsBottomBar: Boolean get() = false
}

@Serializable
data class CategoryEdit(val id: Long) : CategoryForm {
    override val showsBottomBar: Boolean get() = false
}

@Serializable data object Tags : FinoraRoute

@Serializable data object Recurring : FinoraRoute

/** The schedule form: [RecurringNew] or [RecurringEdit]. */
@Serializable sealed interface RecurringForm : FinoraRoute

@Serializable
data object RecurringNew : RecurringForm {
    override val showsBottomBar: Boolean get() = false
}

@Serializable data class RecurringDetail(val id: Long) : FinoraRoute

@Serializable
data class RecurringEdit(val id: Long) : RecurringForm {
    override val showsBottomBar: Boolean get() = false
}

// Events: purchases of several people that are split later.

@Serializable data object Events : FinoraRoute

@Serializable data class EventDetail(val id: Long) : FinoraRoute

/** The event form, name and people: [EventNew] or [EventEdit]. */
@Serializable sealed interface EventForm : FinoraRoute

@Serializable
data object EventNew : EventForm {
    override val showsBottomBar: Boolean get() = false
}

@Serializable
data class EventEdit(val id: Long) : EventForm {
    override val showsBottomBar: Boolean get() = false
}

/** Someone else's purchase, a new one when [purchaseId] is null. Mine is an expense: [TransactionNew] with its event. */
@Serializable
data class EventPurchaseForm(val eventId: Long, val purchaseId: Long? = null) : FinoraRoute {
    override val showsBottomBar: Boolean get() = false
}

/**
 * Splits what isn't split yet, or only [purchaseId], again if need be. [ai] opens the page with the AI sheet, and [shares]
 * with the exact shares of [purchaseId].
 */
@Serializable
data class EventSplit(val eventId: Long, val purchaseId: Long? = null, val ai: Boolean = false, val shares: Boolean = false) : FinoraRoute {
    override val showsBottomBar: Boolean get() = false
}

@Serializable data object Settings : FinoraRoute

/** Payments from notifications that wait to be added. */
@Serializable data object PaymentSuggestions : FinoraRoute

@Serializable data object Data : FinoraRoute

/** [filter]: a FilterCodec string; defaults to "" for the same reason as [TransactionsPreset]. */
@Serializable
data class DataCsv(val filter: String = "") : FinoraRoute {
    companion object
}

/**
 * What the two view models of the transaction form need, from either [TransactionNew] or
 * [TransactionEdit]. Both view models live on the same entry, so they share one argument type.
 */
data class EditorArgs(
    val mode: EditorMode,
    val operationId: Long?,
    val duplicateOf: Long?,
    val sourceAccountId: Long?,
    val eventId: Long? = null,
    val suggestionId: String? = null,
    val destAccountId: Long? = null,
    val amount: String? = null,
)

fun TransactionNew.toEditorArgs(): EditorArgs =
    EditorArgs(
        mode = kind, operationId = null, duplicateOf = duplicateOf, sourceAccountId = sourceAccountId, eventId = eventId, suggestionId = suggestionId,
        destAccountId = destAccountId, amount = amount,
    )

fun TransactionEdit.toEditorArgs(): EditorArgs =
    EditorArgs(mode = kind ?: EditorMode.EXPENSE, operationId = id, duplicateOf = null, sourceAccountId = null)
