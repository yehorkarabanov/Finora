package com.yehor.finora.ui.operations

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.CurrencyChangeNotConfirmedException
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.FutureDateException
import com.yehor.finora.data.repo.OpeningBalanceOrderException
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransferRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.account.balances
import com.yehor.finora.domain.account.keepOnly
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.money.MoneyOverflowException
import com.yehor.finora.domain.operation.EffectiveRate
import com.yehor.finora.domain.operation.TransactionDateTime
import com.yehor.finora.domain.operation.TransferAmountParser
import com.yehor.finora.domain.operation.TransferDraft
import com.yehor.finora.domain.operation.TransferDraftError
import com.yehor.finora.domain.operation.TransferDraftValidator
import com.yehor.finora.domain.operation.TransferItem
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

data class TransferEditUiState(
    val isEdit: Boolean = false,
    val operationId: Long = 0,
    val sourceAccountId: Long? = null,
    val destAccountId: Long? = null,
    val originalSourceId: Long? = null,
    val originalDestId: Long? = null,
    val originalSentMoney: Money? = null,
    val originalReceivedMoney: Money? = null,
    val sentText: String = "",
    val receivedText: String = "",
    /** While true the received amount follows the sent amount (same currency) or waits for input (other currency). */
    val receivedLinked: Boolean = true,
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
    val allAccounts: List<Account> = emptyList(),
    /** People typed as From or To; created together with the transfer. */
    val newDebts: List<NewDebt> = emptyList(),
    val pickerData: AccountPickerData = AccountPickerData(),
    /** Current balance per account id; absent when the balance overflows. */
    val balances: Map<Long, Money> = emptyMap(),
    val sourceChoices: List<PickableAccount> = emptyList(),
    val destChoices: List<PickableAccount> = emptyList(),
    val categories: List<Category> = emptyList(),
    val recentCategoryIds: List<Long> = emptyList(),
    val allTags: List<Tag> = emptyList(),
    val errors: Set<TransferDraftError> = emptySet(),
    val effectiveRate: EffectiveRate? = null,
    val isOverflow: Boolean = false,
    /** Lines such as `100.00 PLN → 100.00 USD`, set when the T12 currency confirmation is needed. */
    val currencyChangeLines: List<String>? = null,
    val showOpeningOrderDialog: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    val deleteSentBack: Money? = null,
    val deleteReceivedRemoved: Money? = null,
    val saved: Boolean = false,
    /** The display currency, used while no account is selected. */
    val displayCurrency: Currency? = null,
    /** The saved fields once the form was ready; null until then. */
    val baseline: TransferFields? = null,
) {
    val hasUnsavedChanges: Boolean get() = baseline != null && savedFields() != baseline

    val sourceAccount: Account? get() = allAccounts.find { it.id == sourceAccountId }
    val destAccount: Account? get() = allAccounts.find { it.id == destAccountId }
    val canSave: Boolean get() = errors.isEmpty()
}

/**
 * The form for a copy of [item] (Duplicate and "repeat last"): both sides, amounts, category, tags and
 * description. An archived account is not carried over. Date and time stay as they are, so a fresh state means now.
 */
internal fun TransferEditUiState.prefilledFrom(item: TransferItem): TransferEditUiState = copy(
    sentText = item.sentMoney.toPlainString(),
    receivedText = item.receivedMoney.toPlainString(),
    sourceAccountId = item.sourceAccount.takeIf { it.status == AccountStatus.ACTIVE }?.id,
    destAccountId = item.destAccount.takeIf { it.status == AccountStatus.ACTIVE }?.id,
    selectedCategoryId = item.category?.id,
    description = item.description.orEmpty(),
    selectedTagIds = item.tags.map { it.id }.toSet(),
    receivedLinked = TransferFormLogic.isLinked(item.sentMoney, item.receivedMoney),
)

@HiltViewModel(assistedFactory = TransferEditViewModel.Factory::class)
class TransferEditViewModel @AssistedInject constructor(
    @Assisted args: EditorArgs,
    private val transferRepository: TransferRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    tagRepository: TagRepository,
    settingsRepository: SettingsRepository,
    pickerSource: AccountPickerSource,
    private val eventRepository: EventRepository,
) : ViewModel() {
    @AssistedFactory interface Factory : KeyedFactory<EditorArgs, TransferEditViewModel>

    // The transfer VM is created for every mode of the unified editor; it only edits or duplicates in Transfer mode.
    private val isTransferMode = args.mode == EditorMode.TRANSFER
    private val operationId: Long? =
        args.operationId?.takeIf { it > 0 && isTransferMode }
    private val duplicateOf: Long? =
        args.duplicateOf?.takeIf { it > 0 && isTransferMode }
    private val presetSourceId: Long? = args.sourceAccountId?.takeIf { it > 0 }
    private val presetDestId: Long? = args.destAccountId?.takeIf { isTransferMode }
    private val presetAmount: String? = args.amount?.takeIf { isTransferMode }

    /** The event this new transfer settles a part of. */
    private val eventId: Long? = args.eventId?.takeIf { isTransferMode && operationId == null }

    private val _state = MutableStateFlow(
        TransferEditUiState(isEdit = operationId != null, operationId = operationId ?: 0),
    )

    val state: StateFlow<TransferEditUiState> = combine(
        _state,
        accountRepository.observeAll(),
        categoryRepository.observeAll(),
        combine(tagRepository.observeAllWithUsage(), tagRepository.observeUsage(), ::Pair),
        combine(settingsRepository.displayCurrency, pickerSource.observe(), ::Pair),
    ) { current, accountsWithBalance, categories, (tagsWithUsage, usage), (display, pickerData) ->
        val accounts = accountsWithBalance.map { it.account } + current.newDebts.map { it.toAccount() }
        fun choices(originalId: Long?) = accounts
            .filter { it.status == AccountStatus.ACTIVE || it.id == originalId }
            .map { PickableAccount(it, isArchivedOriginal = it.status == AccountStatus.ARCHIVED && it.id == originalId) }

        val sourceCurrency = accounts.find { it.id == current.sourceAccountId }?.currency
        val destCurrency = accounts.find { it.id == current.destAccountId }?.currency
        current.copy(
            allAccounts = accounts,
            balances = accountsWithBalance.balances(),
            sourceChoices = choices(current.originalSourceId),
            destChoices = choices(current.originalDestId),
            categories = categories,
            allTags = TagSuggestions.rank(
                tagsWithUsage.map { it.tag }, usage, current.sourceAccountId, current.selectedCategoryId, current.selectedTagIds,
            ),
            pickerData = pickerData,
            displayCurrency = display.currency,
            effectiveRate = TransferFormLogic.effectiveRate(current.sentText, current.receivedText, sourceCurrency, destCurrency),
            errors = TransferDraftValidator.validate(
                sentText = current.sentText,
                receivedText = current.receivedText,
                sourceAccountId = current.sourceAccountId,
                destAccountId = current.destAccountId,
                sourceCurrency = sourceCurrency,
                destCurrency = destCurrency,
                categoryId = current.selectedCategoryId,
                occurredAt = instantOf(current.date, current.time),
                description = current.description,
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
                    if (created.type != CategoryType.TRANSFER) return@collect // the transaction VM handles it
                    onCategoryChange(created.id)
                    createdCategoryId.value = null
                }
        }
    }

    private suspend fun loadInitialData() {
        val source = (operationId ?: duplicateOf)?.let { transferRepository.observeTransfer(it).first() }
        val recent = transferRepository.recentCategoryIds()
        if (source != null) {
            applySource(source)
        } else {
            // From and To start empty. Only an account page can preselect From, and an event all of a repayment.
            val active = accountRepository.getAccounts().filter { it.status == AccountStatus.ACTIVE }
            val source = active.find { it.id == presetSourceId }
            val dest = active.find { it.id == presetDestId }
            val event = eventId?.let { eventRepository.get(it) }
            // Whoever settles up for the first time has no recent category; any one will do then.
            val category = recent.firstOrNull() ?: if (event == null) null else {
                categoryRepository.observeAll().first().firstOrNull { it.type == CategoryType.TRANSFER }?.id
            }
            val current = _state.value
            // The amount is the debt's. What my account gives for it in another currency has to be typed.
            val known = source == null || dest == null || source.currency == dest.currency
            val mineIsKnown = known || dest?.type != AccountType.DEBT
            _state.value = current.copy(
                sourceAccountId = source?.id ?: current.sourceAccountId,
                destAccountId = dest?.id ?: current.destAccountId,
                sentText = presetAmount?.takeIf { mineIsKnown } ?: current.sentText,
                receivedText = presetAmount?.takeIf { known || !mineIsKnown } ?: current.receivedText,
                receivedLinked = current.receivedLinked && (presetAmount == null || mineIsKnown),
                description = event?.name ?: current.description,
                selectedCategoryId = current.selectedCategoryId ?: category,
            )
        }
        _state.value = _state.value.copy(recentCategoryIds = recent)
        // The baseline is the last write: it is taken once the source and the default category are in.
        _state.value = _state.value.withBaseline()
    }

    private fun applySource(item: TransferItem) {
        val prefilled = _state.value.prefilledFrom(item)
        _state.value = if (operationId != null) {
            val split = TransactionDateTime.split(item.occurredAt, ZoneId.systemDefault())
            prefilled.copy(
                sourceAccountId = item.sourceAccount.id,
                destAccountId = item.destAccount.id,
                originalSourceId = item.sourceAccount.id,
                originalDestId = item.destAccount.id,
                originalSentMoney = item.sentMoney,
                originalReceivedMoney = item.receivedMoney,
                hadCategoryBefore = item.category != null,
                date = split.date,
                time = split.time,
                deleteSentBack = item.sentMoney,
                deleteReceivedRemoved = item.receivedMoney,
            )
        } else {
            // Duplicate: date and time default to now, and an archived account is not carried over.
            prefilled
        }
    }

    /** Looks among this form's new people first: [state] follows [_state] with a delay and may not have them yet. */
    private fun TransferEditUiState.currencyOf(accountId: Long?): Currency? =
        newDebts.find { it.id == accountId }?.currency ?: state.value.allAccounts.find { it.id == accountId }?.currency

    /** Applies [update], then re-syncs the received text with the (possibly new) sent text and accounts. */
    private fun update(update: (TransferEditUiState) -> TransferEditUiState) {
        val updated = update(_state.value)
        val next = updated.copy(newDebts = updated.newDebts.keepOnly(updated.sourceAccountId, updated.destAccountId))
        _state.value = next.copy(
            receivedText = TransferFormLogic.syncReceived(
                sentText = next.sentText,
                receivedText = next.receivedText,
                linked = next.receivedLinked,
                sourceCurrency = next.currencyOf(next.sourceAccountId),
                destCurrency = next.currencyOf(next.destAccountId),
            ),
        )
    }

    fun onSentChange(text: String) = update { it.copy(sentText = text, isOverflow = false) }

    /** Editing the received amount by hand unlinks it from the sent amount. */
    fun onReceivedChange(text: String) = update { it.copy(receivedText = text, receivedLinked = false, isOverflow = false) }

    /** "Same amount": the received amount follows the sent amount again (same-currency transfers only). */
    fun onRelinkReceived() = update { it.copy(receivedLinked = true, isOverflow = false) }

    fun onSourceChange(accountId: Long) = update { it.copy(sourceAccountId = accountId, isOverflow = false) }

    fun onDestChange(accountId: Long) = update { it.copy(destAccountId = accountId, isOverflow = false) }

    /** Puts a person who does not exist yet on [side]; they are created by the save. */
    internal fun onNewDebt(side: AccountSide, name: String, currency: Currency) = update {
        val person = newPerson(name, currency, state.value.allAccounts + it.newDebts.map(NewDebt::toAccount))
        val added = it.copy(newDebts = it.newDebts + person, isOverflow = false)
        if (side == AccountSide.SOURCE) added.copy(sourceAccountId = person.id) else added.copy(destAccountId = person.id)
    }

    /** People saved on the Expense tab meanwhile ([stored]: temporary id to stored id) are no longer new here either. */
    fun onDebtsStored(stored: Map<Long, Long>) {
        if (_state.value.newDebts.none { it.id in stored }) return
        update {
            it.copy(
                sourceAccountId = it.sourceAccountId?.let { id -> stored[id] ?: id },
                destAccountId = it.destAccountId?.let { id -> stored[id] ?: id },
            )
        }
    }

    fun onSwap() {
        val current = _state.value
        val swapped = TransferFormLogic.swap(
            TransferSides(current.sourceAccountId, current.destAccountId, current.sentText, current.receivedText),
            current.currencyOf(current.sourceAccountId),
            current.currencyOf(current.destAccountId),
            current.receivedLinked,
        )
        update {
            it.copy(
                sourceAccountId = swapped.sourceAccountId,
                destAccountId = swapped.destAccountId,
                sentText = swapped.sentText,
                receivedText = swapped.receivedText,
                isOverflow = false,
            )
        }
    }

    /** Carries over what was typed on the Expense/Income tab; see [prefilled]. */
    fun prefill(
        amountText: String,
        accountId: Long?,
        date: LocalDate?,
        time: LocalTime?,
        description: String,
        rebase: Boolean,
        newDebts: List<NewDebt> = emptyList(),
    ) {
        update { it.prefilled(amountText, accountId, date, time, description, newDebts) }
        // Rebase after the received amount was re-synced, so the sync itself is not a change.
        if (rebase) _state.value = _state.value.withBaseline()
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

    /** From a save until it is refused: a second tap must not write again. */
    var saving by mutableStateOf(false)
        private set

    fun save(confirmCurrencyChange: Boolean = false, moveOpeningBalanceBack: Boolean = false) {
        if (saving) return
        val current = state.value
        if (!current.canSave) return
        val source = current.sourceAccount ?: return
        val dest = current.destAccount ?: return
        val sent = (TransferAmountParser.parse(current.sentText, source.currency) as? TransferAmountParser.Result.Value)?.minor ?: return
        val received = (TransferAmountParser.parse(current.receivedText, dest.currency) as? TransferAmountParser.Result.Value)?.minor ?: return

        val draft = TransferDraft(
            sourceAccountId = source.id,
            destAccountId = dest.id,
            sentAmountMinor = sent,
            receivedAmountMinor = received,
            categoryId = current.selectedCategoryId,
            occurredAt = instantOf(current.date, current.time),
            description = current.description,
            tagIds = current.selectedTagIds,
            newTagNames = current.pendingTagNames,
        )

        saving = true
        viewModelScope.launch {
            try {
                accountRepository.withNewDebts(current.newDebts) { resolve ->
                    val resolved = draft.copy(
                        sourceAccountId = resolve(draft.sourceAccountId),
                        destAccountId = resolve(draft.destAccountId),
                    )
                    if (current.isEdit) {
                        transferRepository.update(
                            id = current.operationId,
                            draft = resolved,
                            moveOpeningBalanceBack = moveOpeningBalanceBack,
                            confirmCurrencyChange = confirmCurrencyChange,
                        )
                    } else {
                        val id = transferRepository.create(resolved, moveOpeningBalanceBack)
                        eventId?.let { eventRepository.addTransfer(it, id) }
                    }
                }
                _state.value = _state.value.copy(saved = true, currencyChangeLines = null, showOpeningOrderDialog = false)
            } catch (_: CurrencyChangeNotConfirmedException) {
                _state.value = _state.value.copy(
                    currencyChangeLines = currencyChangeLines(current, source.currency, sent, dest.currency, received),
                )
            } catch (_: OpeningBalanceOrderException) {
                _state.value = _state.value.copy(showOpeningOrderDialog = true, currencyChangeLines = null)
            } catch (_: MoneyOverflowException) {
                _state.value = _state.value.copy(isOverflow = true, currencyChangeLines = null, showOpeningOrderDialog = false)
            } catch (_: FutureDateException) {
                // The form validator rejects future dates; this only happens when the clock passes the chosen minute.
            } finally {
                // A saved form is closing and takes no more saves.
                saving = _state.value.saved
            }
        }
    }

    private fun currencyChangeLines(
        current: TransferEditUiState,
        sourceCurrency: Currency,
        sentMinor: Long,
        destCurrency: Currency,
        receivedMinor: Long,
    ): List<String> = listOfNotNull(
        changeLine(current.originalSentMoney, sourceCurrency, sentMinor),
        changeLine(current.originalReceivedMoney, destCurrency, receivedMinor),
    )

    private fun changeLine(old: Money?, newCurrency: Currency, newMinor: Long): String? {
        if (old == null || old.currency.code == newCurrency.code) return null
        val new = Money(newMinor, newCurrency)
        return "${old.toShownString()} ${old.currency.code} → ${new.toShownString()} ${newCurrency.code}"
    }

    fun onDismissCurrencyChange() {
        _state.value = _state.value.copy(currencyChangeLines = null)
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
            transferRepository.delete(id)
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
