package com.yehor.finora.ui.operations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.CurrencyChangeNotConfirmedException
import com.yehor.finora.data.repo.FutureDateException
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.account.keepOnly
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import kotlinx.coroutines.flow.filterNotNull
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.AmountParseResult
import com.yehor.finora.domain.money.AmountParser
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.operation.ReassignmentDialogInfo
import com.yehor.finora.domain.operation.TransactionDateTime
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionDraftValidator
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagNameRules
import com.yehor.finora.domain.tag.TagSuggestions
import com.yehor.finora.ui.navigation.EditorArgs
import com.yehor.finora.ui.navigation.KeyedFactory
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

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
    /** The person typed as the account; created together with the transaction. */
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
    /** The change a delete makes to the account balance. */
    val deleteBalanceChange: Money? = null,
    val saved: Boolean = false,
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
}

/**
 * The form for a copy of [item] (Duplicate and "repeat last"): kind, amount, account, category, tags and
 * description. An archived account is not carried over. Date and time stay as they are, so a fresh state means now.
 */
internal fun TransactionEditUiState.prefilledFrom(item: TransactionItem): TransactionEditUiState {
    val entry = item.entries.first()
    return copy(
        kind = if (item.type == OperationType.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE,
        amountText = Money(Math.abs(entry.money.amountMinor), entry.money.currency).toPlainString(),
        selectedAccountId = entry.account.takeIf { it.status == AccountStatus.ACTIVE }?.id,
        selectedCategoryId = item.category?.id,
        description = item.description.orEmpty(),
        selectedTagIds = item.tags.map { it.id }.toSet(),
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
    private val initialKind: TransactionKind =
        if (mode == EditorMode.INCOME) TransactionKind.INCOME else TransactionKind.EXPENSE

    private val _state = MutableStateFlow(
        TransactionEditUiState(
            isEdit = operationId != null,
            operationId = operationId ?: 0,
            kind = initialKind,
        ),
    )

    val state: StateFlow<TransactionEditUiState> = combine(
        _state,
        accountRepository.observeAll(),
        categoryRepository.observeAll(),
        combine(tagRepository.observeAllWithUsage(), tagRepository.observeUsage(), ::Pair),
        combine(settingsRepository.displayCurrency, pickerSource.observe(), ::Pair),
    ) { current, accountsWithBalance, categories, (tagsWithUsage, usage), (display, pickerData) ->
        val originalId = current.originalAccountId
        val pickable = accountsWithBalance.map { it.account }
            .filter { it.status == AccountStatus.ACTIVE || it.id == originalId }
            .map { PickableAccount(it, isArchivedOriginal = it.status == AccountStatus.ARCHIVED && it.id == originalId) }
        val withAccounts = current.copy(
            accounts = pickable + current.newDebts.map { PickableAccount(it.toAccount(), isArchivedOriginal = false) },
            pickerData = pickerData,
            categories = categories,
            allTags = TagSuggestions.rank(
                tagsWithUsage.map { it.tag }, usage, current.selectedAccountId, current.selectedCategoryId, current.selectedTagIds,
            ),
            displayCurrency = display.currency,
            balances = accountsWithBalance.mapNotNull { row ->
                (row.balance as? Balance.Value)?.let { row.account.id to it.money }
            }.toMap(),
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
            ),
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
        }
        loadRecentCategories(_state.value.kind)
        // The baseline is the last write: it is taken once the source, the default account and the categories are in.
        _state.value = _state.value.withBaseline()
    }

    private fun applySource(item: TransactionItem) {
        val entry = item.entries.first()
        val magnitude = Money(Math.abs(entry.money.amountMinor), entry.money.currency)
        val prefilled = _state.value.prefilledFrom(item)
        _state.value = if (operationId != null) {
            val split = TransactionDateTime.split(item.occurredAt, ZoneId.systemDefault())
            prefilled.copy(
                selectedAccountId = entry.account.id,
                originalAccountId = entry.account.id,
                originalCurrency = entry.account.currency,
                originalMoney = magnitude,
                hadCategoryBefore = item.category != null,
                date = split.date,
                time = split.time,
                deleteBalanceChange = -entry.money,
            )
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

    fun onAccountChange(accountId: Long) {
        _state.value = _state.value.copy(
            selectedAccountId = accountId,
            newDebts = _state.value.newDebts.keepOnly(accountId),
            isOverflow = false,
        )
    }

    /** Selects a person who does not exist yet; they are created by the save. */
    fun onNewDebt(name: String, currency: Currency) {
        val person = newPerson(name, currency, state.value.accounts.map { it.account })
        _state.value = _state.value.copy(selectedAccountId = person.id, newDebts = listOf(person), isOverflow = false)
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
        _state.value = _state.value.prefilled(amountText, accountId, date, time, description, rebase, newDebts)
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
        val parsed = AmountParser.parse(current.amountText, account.currency) as? AmountParseResult.Value ?: return

        val draft = TransactionDraft(
            kind = current.kind,
            accountId = account.id,
            amountMinor = parsed.minor,
            categoryId = current.selectedCategoryId,
            occurredAt = instantOf(current.date, current.time),
            description = current.description,
            tagIds = current.selectedTagIds,
            newTagNames = current.pendingTagNames,
        )

        // From the source, not from [state]: save() has only just set it, and [state] may not have followed yet.
        val createAnother = _state.value.createAnother
        saving = true
        viewModelScope.launch {
            try {
                val storedDebts = accountRepository.withNewDebts(current.newDebts) { resolve ->
                    val resolved = draft.copy(accountId = resolve(draft.accountId))
                    if (current.isEdit) {
                        transactionRepository.update(
                            id = current.operationId,
                            draft = resolved,
                            moveOpeningBalanceBack = moveOpeningBalanceBack,
                            confirmCurrencyChange = confirmCurrencyChange,
                        )
                    } else {
                        transactionRepository.create(resolved, moveOpeningBalanceBack)
                    }
                    current.newDebts.associate { it.id to resolve(it.id) }
                }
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
                        oldFormatted = "${oldMoney.toPlainString()} ${oldMoney.currency.code}",
                        newFormatted = "${Money(parsed.minor, account.currency).toPlainString()} ${account.currency.code}",
                        oldAccountName = current.accounts.find { it.account.id == current.originalAccountId }?.account?.name.orEmpty(),
                        newAccountName = account.name,
                        isExpense = current.kind == TransactionKind.EXPENSE,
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
