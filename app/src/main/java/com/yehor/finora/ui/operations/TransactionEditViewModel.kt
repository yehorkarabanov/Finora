package com.yehor.finora.ui.operations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.capture.PaymentForms
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.CurrencyChangeNotConfirmedException
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.FutureDateException
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.BalanceChange
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.account.balances
import com.yehor.finora.domain.account.keepOnly
import com.yehor.finora.domain.capture.PaymentPrefill
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.AmountParseResult
import com.yehor.finora.domain.money.AmountParser
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.operation.CurrencyReassignment
import com.yehor.finora.domain.operation.ReassignmentDialogInfo
import com.yehor.finora.domain.operation.TransactionDateTime
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionDraftValidator
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.payment.PaymentDraft
import com.yehor.finora.domain.payment.PaymentPlan
import com.yehor.finora.domain.payment.PaymentPlanner
import com.yehor.finora.domain.payment.withDebtsOn
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.DebtTransfer
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.split.toParts
import com.yehor.finora.domain.split.toWrite
import com.yehor.finora.domain.split.withDebtsOn
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagNameRules
import com.yehor.finora.domain.tag.TagSuggestions
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EditorArgs
import com.yehor.finora.ui.navigation.KeyedFactory
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TransactionEditUiState(
    val isEdit: Boolean = false,
    val operationId: Long = 0,
    val kind: TransactionKind = TransactionKind.EXPENSE,
    val amountText: String = "",
    val selectedAccountId: Long? = null,
    val originalAccountId: Long? = null,
    val originalCurrency: Currency? = null,
    val originalMoney: Money? = null,
    val selectedCategoryId: Long? = null,
    val hadCategoryBefore: Boolean = true,
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime = LocalTime.now().withSecond(0).withNano(0),
    /** True once the user picked a date or time, so tab switches know it is worth carrying over. */
    val dateTouched: Boolean = false,
    val description: String = "",
    val selectedTagIds: Set<Long> = emptySet(),
    val pendingTagNames: List<String> = emptyList(),
    /** Stored accounts and [newDebts]. */
    val accounts: List<PickableAccount> = emptyList(),
    /** People typed as the account or in the split; created together with the transaction. */
    val newDebts: List<NewDebt> = emptyList(),
    /** People created by "save and add another": the id they had in the form to the stored one. */
    val storedDebts: Map<Long, Long> = emptyMap(),
    val pickerData: AccountPickerData = AccountPickerData(),
    val categories: List<Category> = emptyList(),
    val recentCategoryIds: List<Long> = emptyList(),
    val allTags: List<Tag> = emptyList(),
    val errors: Set<TransactionDraftError> = emptySet(),
    val isOverflow: Boolean = false,
    val reassignmentInfo: ReassignmentDialogInfo? = null,
    val showOpeningOrderDialog: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    /** The changes a delete makes to balances, the paying account first. */
    val deleteBalanceChanges: List<BalanceChange> = emptyList(),
    val saved: Boolean = false,
    /** For a payment from a notification: an entry that looks like the same one, so it would be there twice. */
    val alreadyRecorded: RecordedAmount? = null,
    /** What the form was filled in with from a notification. */
    val suggested: PaymentPrefill? = null,
    /** The schedule that created this transaction, while it still exists. Only set when editing. */
    val recurringScheduleId: Long? = null,
    val recurringScheduleName: String? = null,
    /** Current balance per account id; absent when the balance overflows. */
    val balances: Map<Long, Money> = emptyMap(),
    /** True while a "save and create another" request is in flight (including its confirmation dialogs). */
    val createAnother: Boolean = false,
    /** Incremented each time "save and create another" succeeds; the screen shows a confirmation. */
    val savedAnotherCount: Int = 0,
    /** The display currency, used while no account is selected. */
    val displayCurrency: Currency? = null,
    /** How the expense is shared, while the kind is Expense; null for an ordinary one. */
    val split: SplitDraft? = null,
    /** Accounts of the saved split: they may stay in it whatever became of them since. */
    val savedSplitIds: Set<Long> = emptySet(),
    /** Who a share can go to; the paying accounts are not among them. */
    val splitPeople: List<PickableAccount> = emptyList(),
    /**
     * The other accounts when several pay the expense; `me` is the rule of the selected one, the main account, whose
     * currency the amount has. Null when it pays alone.
     */
    val payment: SplitDraft? = null,
    /** Accounts of the saved payment: they may stay in it whatever became of them since. */
    val savedPaymentIds: Set<Long> = emptySet(),
    /** The account a payment starts with: the selected one, or the first that can pay when that is a debt. */
    val paymentMain: Account? = null,
    /** The accounts that can pay a part besides [paymentMain]; nobody who has a share is among them. */
    val paymentAccounts: List<PickableAccount> = emptyList(),
    val rates: RateTable = RateTable.EMPTY,
    /** The event this expense is my purchase of. */
    val eventId: Long? = null,
    /** The event whose split wrote this expense: my share of what someone else paid for. It can't be moved. */
    val writtenByEventId: Long? = null,
    val events: List<Event> = emptyList(),
    /** The saved fields once the form was ready; null until then. */
    val baseline: TransactionFields? = null,
) {
    val hasUnsavedChanges: Boolean get() = baseline != null && savedFields() != baseline

    val selectedAccount: Account?
        get() = accounts.find { it.account.id == selectedAccountId }?.account

    val currency: Currency
        get() = formCurrency(selectedAccount?.currency, displayCurrency)

    val canSave: Boolean
        get() = errors.isEmpty() && selectedAccountId != null

    /** [balances] for counting what a payment leaves; empty when editing, because the saved amounts are already in them. */
    val payableBalances: Map<Long, Money> get() = if (isEdit) emptyMap() else balances

    /**
     * What was really paid, while the number that was filled in stands for another currency because the account was changed:
     * 10 € must not be saved as 10 zł without a word.
     */
    val paidInstead: Money?
        get() = suggested?.takeIf { it.currency != null && it.currency != currency && amountText.isNotEmpty() && it.amountText == amountText }?.paid

    /** Somebody paid for me: the amount is my own part, and whoever is added comes on top of it (see [DebtTransfer]). */
    val addsUp: Boolean get() = kind == TransactionKind.EXPENSE && isPaidByDebt

    private val isPaidByDebt: Boolean
        get() = payment == null && (accounts.any { it.account.id == selectedAccountId && it.account.type == AccountType.DEBT } || newDebts.any { it.id == selectedAccountId })

    /** The amount as my part while the form [addsUp]: nothing typed is 0. Null when it is no valid amount. */
    val myPart: Money?
        get() = when (val parsed = AmountParser.parse(amountText, currency)) {
            is AmountParseResult.Empty -> Money.zero(currency)
            is AmountParseResult.Value -> Money(parsed.minor, currency).takeIf { it.amountMinor >= 0 }
            else -> null
        }

    /** The whole amount, when it is a valid one: what is typed, with everybody's part on top while the form [addsUp]. */
    val total: Money?
        get() = if (addsUp && sharing.isNotEmpty()) resolvedSplit?.total?.takeIf { it.amountMinor > 0 } else amountIn(currency)

    /** [total] for the payment sheet, in the currency of the account it starts with: a selected debt may have another one. */
    val paymentTotal: Money? get() = paymentMain?.let { amountIn(it.currency, whole()?.total?.toPlainString() ?: amountText) }

    private fun amountIn(currency: Currency, text: String = amountText): Money? =
        (AmountParser.parse(text, currency) as? AmountParseResult.Value)?.minor?.takeIf { it > 0 }?.let { Money(it, currency) }

    /** The people of the split who can have a share now. The paying account can't; it is back once another one pays. */
    private val sharing: List<SplitPerson>
        get() = splitPeople.currencies().let { known -> split?.people.orEmpty().filter { it.accountId in known } }

    /** The shares of the current amount. */
    val resolvedSplit: ResolvedSplit?
        get() {
            val people = sharing
            if (kind != TransactionKind.EXPENSE || split == null || people.isEmpty()) return null
            val currencies = splitPeople.currencies()
            if (addsUp) return myPart?.let { DebtTransfer.resolve(it, people, currencies::getValue, rates) }
            val total = amountIn(currency) ?: return null
            return SplitCalculator.resolve(split.copy(people = people), total, currencies::getValue, rates)
        }

    /** What a debt paid with everybody added, whoever pays now; null when an account pays. */
    private fun whole(): ResolvedSplit? =
        if (addsUp && split != null) myPart?.let { DebtTransfer.resolve(it, split.people, { currency }, RateTable.EMPTY) } else null

    /**
     * The form with [accountId] paying alone. The record stays the same whoever pays, so the amount is another one: what a
     * debt pays is my part with the others' on top of it, what an account pays is the whole and is divided.
     */
    internal fun paidBy(accountId: Long?): TransactionEditUiState {
        val next = copy(selectedAccountId = accountId, payment = null, isOverflow = false)
        if (split == null || next.isPaidByDebt == isPaidByDebt) return next
        val (amount, shared) = if (next.isPaidByDebt) {
            resolvedSplit?.let { it.mine to it.toParts(split) }
        } else {
            whole()?.let { it.total to SplitDraft(it.myRule, split.people.zip(it.people) { person, share -> person.copy(rule = share.rule) }) }
        } ?: return next.copy(split = null)
        return next.copy(amountText = amount.asTyped(), split = shared)
    }

    /** A saved split, or a copy of it, as the form has it: when a debt paid alone, the amount is my part. */
    internal fun withSplitOf(item: TransactionItem, draft: SplitDraft?): TransactionEditUiState {
        val saved = item.split
        val payer = item.payer.account
        if (saved == null || payment != null || payer.type != AccountType.DEBT || payer.id != selectedAccountId) return copy(split = draft)
        return copy(amountText = saved.mine.asTyped(), split = draft?.let(saved::toParts))
    }

    /** [payment] while it counts: an income has one account, and the others are back when it is an expense again. */
    val severalPay: SplitDraft? get() = payment.takeIf { kind == TransactionKind.EXPENSE }

    /** What each account pays of the current amount; null when one pays alone. */
    val resolvedPayment: ResolvedSplit?
        get() {
            val total = total ?: return null
            val payment = severalPay ?: return null
            val currencies = paymentAccounts.currencies()
            val others = payment.people.filter { it.accountId in currencies }
            if (others.isEmpty()) return null
            return SplitCalculator.resolve(payment.copy(people = others), total, currencies::getValue, rates)
        }

    /** The expenses of a payment, or what stops it; null with one account, or while an amount in it is wrong or missing. */
    val paymentPlan: PaymentPlan?
        get() {
            val paid = resolvedPayment ?: return null
            val main = selectedAccount ?: return null
            val debts = resolvedSplit
            if (listOfNotNull(paid, debts).any { it.excess != null || it.missingAmount != null }) return null
            val currencies = splitPeople.currencies() + paymentAccounts.currencies() + (main.id to main.currency)
            return PaymentPlanner.plan(main.id, paid, debts, currencies::getValue)
        }

    val splitRow: SplitRowState
        get() = when {
            kind != TransactionKind.EXPENSE -> SplitRowState.Hidden
            // My share of what somebody paid in an event: with others in it the event would no longer agree.
            addsUp && writtenByEventId != null && split == null -> SplitRowState.Hidden
            addsUp -> SplitRowState.Transfer(resolvedSplit?.takeIf { it.sharing.isNotEmpty() })
            total == null -> SplitRowState.NoAmount
            else -> resolvedSplit?.let { SplitRowState.Shared(it) } ?: SplitRowState.Empty
        }

    val eventRow: EventRowState
        get() {
            fun named(id: Long?) = events.find { it.id == id }
            val event = named(eventId)
            return when {
                kind != TransactionKind.EXPENSE -> EventRowState.Hidden
                writtenByEventId != null -> named(writtenByEventId)?.let { EventRowState.WrittenBy(it.name) } ?: EventRowState.Hidden
                // An expense that is in the event already stays there, though its account has become a debt since.
                selectedAccount?.type == AccountType.DEBT && !(event != null && selectedAccountId == originalAccountId && eventId == baseline?.eventId) ->
                    if (event == null) EventRowState.Hidden else EventRowState.FromDebt
                event != null -> EventRowState.In(event.name)
                // Someone who has no events is not asked about them.
                events.isEmpty() -> EventRowState.Hidden
                else -> EventRowState.None
            }
        }

    /** True when the "Split" row has a warning or an error, so the row should be seen before saving. */
    val splitNeedsLook: Boolean get() = splitRow.split.needsLook()

    /** [splitNeedsLook], or the same for the accounts of a payment or for its amount. */
    val billNeedsLook: Boolean
        get() = splitNeedsLook || paidInstead != null || resolvedPayment.needsLook() || paymentPlan is PaymentPlan.DebtsDontFit || paymentPlan is PaymentPlan.MainPaysNothing

    private fun ResolvedSplit?.needsLook(): Boolean =
        this != null && (excess != null || missingAmount != null || mineStale || people.any { it.shareStale || it.recordedStale })

    internal fun splitErrors(): Set<TransactionDraftError> = setOfNotNull(
        TransactionDraftError.SPLIT_TOO_MUCH.takeIf { splitRow.split?.excess != null },
        TransactionDraftError.SPLIT_AMOUNT_MISSING.takeIf { splitRow.split?.missingAmount != null },
        // Together they are more than can be counted.
        TransactionDraftError.AMOUNT_OUT_OF_RANGE.takeIf { addsUp && sharing.isNotEmpty() && myPart != null && resolvedSplit == null },
    )

    internal fun paymentErrors(): Set<TransactionDraftError> = setOfNotNull(
        TransactionDraftError.PAYMENT_TOO_MUCH.takeIf { resolvedPayment?.excess != null },
        TransactionDraftError.PAYMENT_AMOUNT_MISSING.takeIf { resolvedPayment?.missingAmount != null },
        TransactionDraftError.DEBTS_DONT_FIT.takeIf { paymentPlan is PaymentPlan.DebtsDontFit },
        TransactionDraftError.MAIN_PAYS_NOTHING.takeIf { paymentPlan is PaymentPlan.MainPaysNothing },
    )

    /** The people typed here who the form still refers to when [accountId] pays. */
    internal fun newDebtsWith(accountId: Long?, among: List<NewDebt> = newDebts): List<NewDebt> =
        among.keepOnly(accountId, *split?.people.orEmpty().map { it.accountId }.toTypedArray())
}

/** What the form's "Event" row shows. */
sealed interface EventRowState {
    data object Hidden : EventRowState
    data object None : EventRowState
    data class In(val name: String) : EventRowState
    data class WrittenBy(val name: String) : EventRowState
    data object FromDebt : EventRowState
}

/** An amount as the keypad would have it: 0 is nothing typed yet. */
private fun Money.asTyped(): String = if (amountMinor == 0L) "" else toPlainString()

private fun List<PickableAccount>.currencies(): Map<Long, Currency> = associate { it.account.id to it.account.currency }

/** What a delete gives back to the balances: the accounts that paid come first, then the debts; one change each. */
private fun TransactionItem.balancesGivenBack(): List<BalanceChange> =
    entries.sortedBy { it.money.amountMinor > 0 }.groupBy { it.account }.map { (account, list) -> BalanceChange(account, -list.map { it.money }.reduce(Money::plus)) }

/** What the last row of the form shows: "Split" for an account, "Debt transfer" when a debt paid. */
sealed interface SplitRowState {
    val split: ResolvedSplit? get() = null

    data object Hidden : SplitRowState
    data object NoAmount : SplitRowState
    data object Empty : SplitRowState
    data class Shared(override val split: ResolvedSplit) : SplitRowState

    /** [split] has those who were added to my debt; null while there is nobody. */
    data class Transfer(override val split: ResolvedSplit?) : SplitRowState
}

/**
 * The form for a copy of [item] (Duplicate and "repeat last"): kind, amount, account, category, tags and
 * description, the split without people who can't be shared with any more, and the payment without accounts that can't pay
 * any more. An archived account is not carried over. Date and time stay as they are, so a fresh state means now.
 */
internal fun TransactionEditUiState.prefilledFrom(item: TransactionItem): TransactionEditUiState {
    val payment = item.payment?.toNewDraft()
    return copy(
        kind = if (item.type == OperationType.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE,
        amountText = item.total.toPlainString(),
        selectedAccountId = payment?.mainId ?: item.payer.account.takeIf { it.status == AccountStatus.ACTIVE }?.id,
        selectedCategoryId = item.category?.id,
        description = item.description.orEmpty(),
        selectedTagIds = item.tags.map { it.id }.toSet(),
        payment = payment?.others,
    ).withSplitOf(item, item.split?.toNewDraft())
}

/** The form for a payment from a notification. An account it could not tell stays the form's own default. */
internal fun TransactionEditUiState.prefilledFrom(payment: PaymentPrefill, zone: ZoneId): TransactionEditUiState {
    val paidAt = TransactionDateTime.split(payment.occurredAt, zone)
    return copy(
        kind = payment.kind,
        amountText = payment.amountText,
        selectedAccountId = payment.accountId ?: selectedAccountId,
        selectedCategoryId = payment.categoryId,
        description = payment.note,
        date = paidAt.date,
        time = paidAt.time,
        dateTouched = true,
        alreadyRecorded = payment.alreadyRecorded,
        suggested = payment,
    )
}

@HiltViewModel(assistedFactory = TransactionEditViewModel.Factory::class)
class TransactionEditViewModel @AssistedInject constructor(
    @Assisted args: EditorArgs,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val recurringRepository: RecurringRepository,
    categoryRepository: CategoryRepository,
    tagRepository: TagRepository,
    settingsRepository: SettingsRepository,
    pickerSource: AccountPickerSource,
    rateRepository: RateRepository,
    private val eventRepository: EventRepository,
    private val payments: PaymentForms = PaymentForms.None,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<EditorArgs, TransactionEditViewModel>

    // This VM is created for every mode of the unified editor; in Transfer mode it is a fresh Expense draft.
    private val mode = args.mode

    /** The tab the route asked for; Expense/Income of an existing operation is only known once it loads. */
    val initialMode: EditorMode get() = mode
    private val operationId: Long? =
        args.operationId?.takeIf { it > 0 && mode != EditorMode.TRANSFER }
    private val duplicateOf: Long? =
        args.duplicateOf?.takeIf { it > 0 && mode != EditorMode.TRANSFER }
    /** Account the editor was opened for (account detail actions); only used for a new transaction. */
    private val presetArg: Long = args.sourceAccountId ?: -1L
    /** The payment this form was opened for; null again once it is saved, so "add another" is an ordinary entry. */
    private var suggestionId: String? = args.suggestionId
    private val initialKind: TransactionKind =
        if (mode == EditorMode.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE

    private val _state = MutableStateFlow(
        TransactionEditUiState(
            isEdit = operationId != null,
            operationId = operationId ?: 0,
            kind = initialKind,
            eventId = args.eventId,
        ),
    )

    val state: StateFlow<TransactionEditUiState> = combine(
        _state,
        accountRepository.observeAll(),
        categoryRepository.observeAll(),
        combine(tagRepository.observeAllWithUsage(), tagRepository.observeUsage(), ::Pair),
        combine(
            combine(settingsRepository.displayCurrency, pickerSource.observe(), rateRepository.observeTable(), ::Triple),
            eventRepository.observeAll(),
            ::Pair,
        ),
    ) { current, accountsWithBalance, categories, (tagsWithUsage, usage), (shared, events) ->
        val (display, pickerData, rates) = shared
        val originalId = current.originalAccountId
        val pickable = accountsWithBalance.map { it.account }
            .filter { it.status == AccountStatus.ACTIVE || it.id == originalId || it.id in current.savedPaymentIds }
            .map { PickableAccount(it, isArchivedOriginal = it.status == AccountStatus.ARCHIVED) }
        val newPeople = current.newDebts.map { PickableAccount(it.toAccount(), isArchivedOriginal = false) }
        // Nobody pays a part and owes one at once: who is in the split can't pay, and the other way round.
        val owing = current.split?.people.orEmpty().map { it.accountId }.toSet()
        val paying = current.payment?.people.orEmpty().map { it.accountId }.toSet() + setOfNotNull(current.selectedAccountId)
        val payers = pickable.filter { (it.account.type != AccountType.DEBT || it.account.id in current.savedPaymentIds) && it.account.id !in owing }
        val main = payers.find { it.account.id == current.selectedAccountId } ?: payers.firstOrNull()
        val withAccounts = current.copy(
            accounts = pickable + newPeople,
            splitPeople = accountsWithBalance.map { it.account }
                .filter { it.id in current.savedSplitIds || (it.status == AccountStatus.ACTIVE && it.type == AccountType.DEBT) }
                .map { PickableAccount(it, isArchivedOriginal = it.status == AccountStatus.ARCHIVED) }
                .plus(newPeople)
                .filter { it.account.id !in paying },
            paymentMain = main?.account,
            paymentAccounts = payers.filter { it != main },
            rates = rates,
            events = events,
            pickerData = pickerData,
            categories = categories,
            allTags = TagSuggestions.rank(
                tagsWithUsage.map { it.tag }, usage, current.selectedAccountId, current.selectedCategoryId, current.selectedTagIds,
            ),
            displayCurrency = display.currency,
            balances = accountsWithBalance.balances(),
        )
        withAccounts.copy(
            errors = TransactionDraftValidator.validate(
                amountText = current.amountText,
                accountId = current.selectedAccountId,
                categoryId = current.selectedCategoryId,
                occurredAt = instantOf(current.date, current.time),
                description = current.description,
                currency = withAccounts.currency,
                isEdit = current.isEdit,
                hadCategoryBefore = current.hadCategoryBefore,
                // My part may be nothing when there is somebody else's.
                mayBeZero = withAccounts.addsUp && withAccounts.total != null,
            ) + withAccounts.splitErrors() + withAccounts.paymentErrors() +
                setOfNotNull(TransactionDraftError.EVENT_FROM_DEBT.takeIf { withAccounts.eventRow == EventRowState.FromDebt }),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), _state.value)

    // A category created from the picker, until it shows up in the categories flow and is selected.
    private val createdCategoryId = MutableStateFlow<Long?>(null)

    /** The category form opened from this editor created [id]; it is selected once it loads. */
    fun onCategoryCreated(id: Long) {
        createdCategoryId.value = id
    }

    init {
        viewModelScope.launch { loadInitialData() }
        // Category created from the picker: select it once it shows up in the categories flow.
        viewModelScope.launch {
            combine(
                createdCategoryId,
                categoryRepository.observeAll(),
            ) { id, categories -> categories.firstOrNull { it.id == id } }
                .filterNotNull()
                .collect { created ->
                    if (created.type == CategoryType.TRANSFER) return@collect // the transfer VM handles it
                    val kind = if (created.type == CategoryType.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE
                    if (_state.value.kind == kind) onCategoryChange(created.id)
                    createdCategoryId.value = null
                }
        }
    }

    private suspend fun loadInitialData() {
        val source = (operationId ?: duplicateOf)?.let { transactionRepository.observeTransaction(it).first() }
        if (source != null) {
            applySource(source)
            if (operationId != null) {
                if (source.event == null) {
                    // Queried first: a copy started before the query would undo what is typed meanwhile.
                    val writtenBy = eventRepository.eventOf(operationId)
                    _state.value = _state.value.copy(writtenByEventId = writtenBy)
                }
                source.recurringScheduleId?.let { scheduleId ->
                    val name = recurringRepository.observeSchedule(scheduleId).first()?.name
                    if (name != null) {
                        _state.value = _state.value.copy(recurringScheduleId = scheduleId, recurringScheduleName = name)
                    }
                }
            }
        } else {
            val accounts = accountRepository.getAccounts()
            presetAccountId(presetArg, accounts, defaultNewAccountId(transactionRepository.defaultAccountId(), accounts))?.let { accountId ->
                _state.value = _state.value.copy(selectedAccountId = accountId)
            }
            suggestionId?.let { payments.prefill(it) }?.let { _state.value = _state.value.prefilledFrom(it, ZoneId.systemDefault()) }
        }
        loadRecentCategories(_state.value.kind)
        // The baseline is the last write: it is taken once the source, the default account and the categories are in.
        _state.value = _state.value.withBaseline()
    }

    private fun applySource(item: TransactionItem) {
        val entry = item.payer
        val payment = item.payment?.toDraft()
        val prefilled = _state.value.prefilledFrom(item)
        _state.value = if (operationId != null) {
            val split = TransactionDateTime.split(item.occurredAt, ZoneId.systemDefault())
            prefilled.copy(
                selectedAccountId = entry.account.id,
                originalAccountId = entry.account.id,
                originalCurrency = entry.account.currency,
                originalMoney = item.total,
                hadCategoryBefore = item.category != null,
                date = split.date,
                time = split.time,
                deleteBalanceChanges = item.balancesGivenBack(),
                payment = payment?.others,
                savedPaymentIds = item.payment?.accounts.orEmpty().map { it.id }.toSet(),
                savedSplitIds = item.split?.shares.orEmpty().map { it.account.id }.toSet(),
                eventId = item.event?.eventId,
            ).withSplitOf(item, item.split?.toDraft())
        } else {
            // Duplicate: date and time default to now, and an archived account is not carried over.
            prefilled
        }
    }

    private suspend fun loadRecentCategories(kind: TransactionKind) {
        // Queried first: a copy started before the query would undo what is typed meanwhile.
        val recent = transactionRepository.recentCategoryIds(kind)
        _state.value = _state.value.copy(recentCategoryIds = recent)
    }

    fun onKindChange(newKind: TransactionKind) {
        if (_state.value.isEdit || _state.value.kind == newKind) return
        _state.value = _state.value.copy(kind = newKind, selectedCategoryId = null)
        viewModelScope.launch { loadRecentCategories(newKind) }
    }

    fun onAmountChange(text: String) {
        _state.value = _state.value.copy(amountText = text, isOverflow = false)
    }

    /** What the form holds, with the lists it is worked out from: only [state] has those. */
    private fun current(): TransactionEditUiState = state.value.let { shown ->
        _state.value.copy(accounts = shown.accounts, splitPeople = shown.splitPeople, rates = shown.rates, displayCurrency = shown.displayCurrency)
    }

    fun onAccountChange(accountId: Long) {
        val next = current().paidBy(accountId)
        _state.value = next.copy(newDebts = next.newDebtsWith(accountId))
    }

    /** The payment sheet's result: one account pays everything, or several pay their parts. */
    fun onPaymentChange(draft: PaymentDraft) {
        val next = current().paidBy(draft.mainId)
        _state.value = next.copy(
            amountText = draft.amount?.toPlainString() ?: next.amountText,
            payment = draft.others,
            newDebts = next.newDebtsWith(draft.mainId),
        )
    }

    /** Selects a person who does not exist yet; they are created by the save. */
    fun onNewDebt(name: String, currency: Currency) {
        val current = current()
        val person = newPerson(name, currency, current.accounts.map { it.account })
        val next = current.copy(newDebts = current.newDebts + person).paidBy(person.id)
        _state.value = next.copy(newDebts = next.newDebtsWith(person.id))
    }

    /** The split sheet's result: null when the expense is not shared; [newDebts] are the people created there. */
    fun onSplitChange(split: SplitDraft?, newDebts: List<NewDebt> = emptyList()) {
        val next = _state.value.copy(split = split, isOverflow = false)
        _state.value = next.copy(newDebts = next.newDebtsWith(next.selectedAccountId, among = next.newDebts.with(newDebts)))
    }

    /** Puts the expense into an event, or out of it when [eventId] is null. */
    fun onEventChange(eventId: Long?) {
        _state.value = _state.value.copy(eventId = eventId)
    }

    fun onCategoryChange(categoryId: Long?) {
        _state.value = _state.value.copy(selectedCategoryId = categoryId)
    }

    fun onDateChange(date: LocalDate) {
        _state.value = _state.value.copy(date = date, dateTouched = true)
    }

    fun onTimeChange(time: LocalTime) {
        _state.value = _state.value.copy(time = time, dateTouched = true)
    }

    /** Carries over what was typed on the Transfer tab; see [prefilled]. */
    fun prefill(
        amountText: String,
        accountId: Long?,
        date: LocalDate?,
        time: LocalTime?,
        description: String,
        rebase: Boolean,
        newDebts: List<NewDebt> = emptyList(),
    ) {
        _state.value = current().prefilled(amountText, accountId, date, time, description, rebase, newDebts)
    }

    fun onDescriptionChange(description: String) {
        _state.value = _state.value.copy(description = description)
    }

    fun onToggleTag(tagId: Long) {
        val current = _state.value.selectedTagIds
        _state.value = _state.value.copy(
            selectedTagIds = if (tagId in current) current - tagId else current + tagId,
        )
    }

    fun onAddPendingTag(name: String) {
        val normalized = TagNameRules.normalize(name)
        if (TagNameRules.validate(normalized) != null) return
        val key = TagNameRules.key(normalized)
        if (_state.value.pendingTagNames.none { TagNameRules.key(it) == key }) {
            _state.value = _state.value.copy(pendingTagNames = _state.value.pendingTagNames + normalized)
        }
    }

    fun onRemovePendingTag(name: String) {
        _state.value = _state.value.copy(pendingTagNames = _state.value.pendingTagNames - name)
    }

    /** Saves the form. With [createAnother] (new transactions only) the form is reset for the next entry instead of closing. */
    fun save(createAnother: Boolean = false) {
        _state.value = _state.value.copy(createAnother = createAnother && !_state.value.isEdit)
        submit()
    }

    fun onConfirmCurrencyChange() = submit(confirmCurrencyChange = true)

    fun onConfirmOpeningOrder() {
        onDismissOpeningOrder()
        // The currency check runs before the opening-order check, so a currency
        // change has already been confirmed when this dialog appears.
        submit(confirmCurrencyChange = true, moveOpeningBalanceBack = true)
    }

    /** From a save until it is refused or the form is ready for the next entry: a second tap must not write again. */
    private var saving = false

    private fun submit(confirmCurrencyChange: Boolean = false, moveOpeningBalanceBack: Boolean = false) {
        if (saving) return
        val current = state.value
        if (!current.canSave) return
        val account = current.selectedAccount ?: return
        val total = current.total ?: return

        val parts = (current.paymentPlan as? PaymentPlan.Ready)?.parts.orEmpty()
        // Whatever is divided to a single account is an ordinary expense from it.
        val single = parts.singleOrNull()
        val draft = TransactionDraft(
            kind = current.kind,
            accountId = parts.firstOrNull()?.accountId ?: account.id,
            amountMinor = total.amountMinor,
            categoryId = current.selectedCategoryId,
            occurredAt = instantOf(current.date, current.time),
            description = current.description,
            tagIds = current.selectedTagIds,
            newTagNames = current.pendingTagNames,
            split = if (parts.isEmpty()) current.resolvedSplit?.toWrite() else single?.split,
            parts = if (single == null) parts else emptyList(),
        )
        // Someone without a share is not recorded, so they don't get a debt either.
        val newDebts = current.newDebts.keepOnly(account.id, *current.resolvedSplit?.sharing.orEmpty().map { it.accountId }.toTypedArray())

        // From the source, not from [state]: save() has only just set it, and [state] may not have followed yet.
        val createAnother = _state.value.createAnother
        saving = true
        viewModelScope.launch {
            try {
                var createdId: Long? = null
                val storedDebts = accountRepository.withNewDebts(newDebts) { resolve ->
                    val resolved = draft.copy(
                        accountId = resolve(draft.accountId),
                        split = draft.split?.withDebtsOn(resolve),
                        parts = draft.parts.map { it.withDebtsOn(resolve) },
                    )
                    val id = if (current.isEdit) {
                        transactionRepository.update(
                            id = current.operationId,
                            draft = resolved,
                            moveOpeningBalanceBack = moveOpeningBalanceBack,
                            confirmCurrencyChange = confirmCurrencyChange,
                        )
                        current.operationId
                    } else {
                        transactionRepository.create(resolved, moveOpeningBalanceBack).also { createdId = it }
                    }
                    val event = current.eventId.takeIf { current.kind == TransactionKind.EXPENSE }
                    if (event != current.baseline?.eventId.takeIf { current.isEdit }) eventRepository.setEvent(id, event)
                    newDebts.associate { it.id to resolve(it.id) }
                }
                val suggestion = suggestionId
                val operationId = createdId
                if (suggestion != null && operationId != null) {
                    payments.onSaved(suggestion, operationId, storedDebts[draft.accountId] ?: draft.accountId, draft.categoryId)
                }
                suggestionId = null
                if (createAnother) {
                    continueWith(storedDebts)
                    resetForNextEntry()
                } else {
                    _state.value = _state.value.copy(saved = true, reassignmentInfo = null, showOpeningOrderDialog = false)
                }
            } catch (_: CurrencyChangeNotConfirmedException) {
                val oldMoney = current.originalMoney ?: return@launch
                _state.value = _state.value.copy(
                    reassignmentInfo = ReassignmentDialogInfo(
                        before = oldMoney,
                        after = total,
                        balanceChanges = CurrencyReassignment.balanceChanges(current.deleteBalanceChanges, draft) { id ->
                            (current.accounts + current.splitPeople).find { it.account.id == id }?.account
                        },
                    ),
                )
            } catch (_: OpeningBalanceOrderException) {
                _state.value = _state.value.copy(showOpeningOrderDialog = true, reassignmentInfo = null)
            } catch (_: MoneyOverflowException) {
                _state.value = _state.value.copy(isOverflow = true, reassignmentInfo = null, showOpeningOrderDialog = false)
            } catch (_: FutureDateException) {
                // The form validator rejects future dates; this only happens when the clock passes the chosen minute.
            } finally {
                // A saved form is closing and takes no more saves.
                saving = _state.value.saved
            }
        }
    }

    /** The people just created are accounts like any other from here on: the next entry must not create them again. */
    private suspend fun continueWith(storedDebts: Map<Long, Long>) {
        if (storedDebts.isEmpty()) return
        // Until the list has them, the form would have no account to show.
        accountRepository.observeAll().first { list -> list.map { it.account.id }.containsAll(storedDebts.values) }
        val current = _state.value
        _state.value = current.copy(
            selectedAccountId = current.selectedAccountId?.let { storedDebts[it] ?: it },
            newDebts = emptyList(),
            storedDebts = current.storedDebts + storedDebts,
        )
    }

    /** Keeps kind, account and date (batch entry usually shares them) and clears the rest. */
    private fun resetForNextEntry() {
        _state.value = _state.value.nextEntry(LocalTime.now())
        // Not a part of the save: the next entry can be typed and saved meanwhile.
        viewModelScope.launch { loadRecentCategories(_state.value.kind) }
    }

    /** The payment this form was opened for is in the app already: nothing is saved, and it is not offered again. */
    fun onSkipSuggestion() {
        val id = suggestionId ?: return
        viewModelScope.launch {
            payments.onSkipped(id)
            _state.value = _state.value.copy(saved = true)
        }
    }

    fun onDismissReassignment() {
        _state.value = _state.value.copy(reassignmentInfo = null)
    }

    fun onDismissOpeningOrder() {
        _state.value = _state.value.copy(showOpeningOrderDialog = false)
    }

    fun onDeleteRequest() {
        _state.value = _state.value.copy(showDeleteConfirm = true)
    }

    fun onDismissDelete() {
        _state.value = _state.value.copy(showDeleteConfirm = false)
    }

    fun onConfirmDelete() {
        val id = _state.value.operationId
        viewModelScope.launch {
            transactionRepository.delete(id)
            _state.value = _state.value.copy(saved = true, showDeleteConfirm = false)
        }
    }

    private fun instantOf(date: LocalDate, time: LocalTime): Long =
        TransactionDateTime.combine(
            TransactionDateTime.pickerUtcMidnight(date),
            time.hour,
            time.minute,
            ZoneId.systemDefault(),
        )
}
