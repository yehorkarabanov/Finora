package com.yehor.finora.ui.split

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.DebtTransfer
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ResolvedShare
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.split.recordedFrom
import com.yehor.finora.domain.split.ruleFrom
import com.yehor.finora.domain.split.save
import java.math.BigDecimal
import java.math.RoundingMode

enum class ShareUnit { MONEY, PERCENT }

/** Which amount the keypad edits: the share, or what goes into a debt of another currency. */
enum class ShareTarget { SHARE, RECORDED }

/**
 * The share the keypad is open for; [accountId] is null for mine. Until something is typed ([typed] is null) the
 * current amount is shown, and the first digit replaces it.
 */
data class ShareEdit(
    val accountId: Long?,
    val target: ShareTarget = ShareTarget.SHARE,
    val unit: ShareUnit = ShareUnit.MONEY,
    val typed: String? = null,
)

/** Everything the sheet changes. [order] is the order of the rows, fixed while people are ticked and unticked. */
internal data class SplitSheetData(
    val me: ShareRule?,
    val people: List<SplitPerson>,
    val order: List<Long>,
    val newDebts: List<NewDebt> = emptyList(),
    val edit: ShareEdit? = null,
    val undo: ShareUndo? = null,
)

/** A share as it was when a calculation started from [text]. */
internal data class ShareUndo(val accountId: Long?, val text: String, val rule: ShareRule, val recorded: Recorded?)

/** What the rows of a sheet are to its bill. */
enum class BillMode {
    /** People who share it. The first row is me, and a part nobody took is mine, so I am ticked again by myself. */
    SHARED,

    /** Accounts that pay it, the first row too: unticking that one gives its part to another, and somebody always pays. */
    PAID,

    /** People whose debts I take over, on top of my own part ([DebtTransfer]). Nothing is divided, and I have no row. */
    ADDED,
}

/**
 * State of a sheet that divides a bill of [base]: who has a part in it and how each part was set. It only edits rules;
 * every amount comes from [SplitCalculator], or from [DebtTransfer] when the parts are [BillMode.ADDED] to [base].
 * [accounts] are those that may be ticked, in the order to show them.
 */
@Stable
class SplitSheetState internal constructor(private val base: Money, accounts: List<Account>, data: SplitSheetData, private val mode: BillMode = BillMode.SHARED) {

    constructor(base: Money, initial: SplitDraft?, accounts: List<Account>, mode: BillMode = BillMode.SHARED) : this(
        base,
        accounts,
        SplitSheetData(
            me = if (initial == null) ShareRule.Equal else initial.me,
            people = initial?.people.orEmpty(),
            order = (initial?.people.orEmpty().map { it.accountId } + accounts.map { it.id }).distinct(),
        ),
        mode,
    )

    /** The parts are added up instead of dividing the bill. */
    val addsUp: Boolean get() = mode == BillMode.ADDED

    /** The whole bill. */
    val total: Money get() = if (addsUp) resolve(RateTable.EMPTY).total else base

    /** Follows the accounts while the sheet is open. */
    var accounts: List<Account> by mutableStateOf(accounts)

    /** Debts that are found by typing but not listed; one that is ticked gets a row like the others. */
    var findable: List<Account> by mutableStateOf(emptyList())

    private var data by mutableStateOf(data)

    val edit: ShareEdit? get() = data.edit

    /** People created here; they exist only when the bill is saved. */
    val newDebts: List<NewDebt> get() = data.newDebts

    private val known: Map<Long, Account> get() = (accounts + findable + newDebts.map { it.toAccount() }).associateBy { it.id }

    /** The ticked people as they were at the start, then the others. */
    val rows: List<Account>
        get() {
            val known = known
            return data.order.mapNotNull { known[it] } + accounts.filter { it.id !in data.order }
        }

    /** I am ticked again by myself when the others leave a part of the bill to nobody. */
    fun isTicked(id: Long?): Boolean = when {
        id != null -> data.people.any { it.accountId == id }
        else -> data.me != null || (visiblePeople().isNotEmpty() && resolve(RateTable.EMPTY).myRule != null)
    }

    fun resolve(rates: RateTable): ResolvedSplit {
        val known = known
        val people = visiblePeople()
        val added = if (addsUp) DebtTransfer.resolve(base, people, { known.getValue(it).currency }, rates) else null
        // More than can be counted is more than there is of the bill.
        return added ?: SplitCalculator.resolve(SplitDraft(data.me, people), base, { known.getValue(it).currency }, rates)
    }

    /** What the sheet gives back: null when nobody else is ticked. Somebody added with nothing is not added. */
    fun result(rates: RateTable): SplitDraft? =
        when {
            addsUp -> orderedPeople().filter { it.rule != nothing }.takeIf { it.isNotEmpty() }?.let { SplitDraft(ShareRule.Equal, it) }
            data.people.isEmpty() -> null
            visiblePeople().isEmpty() -> SplitDraft(data.me, orderedPeople())
            else -> SplitDraft(resolve(rates).myRule, orderedPeople())
        }

    /** The people in the order of the rows: the first of them gets the rounding when I am not in the split. */
    private fun orderedPeople() = data.people.sortedBy { data.order.indexOf(it.accountId) }

    /** Without someone who has no row now, such as the account that pays; they stay in the split for later. */
    private fun visiblePeople(): List<SplitPerson> {
        val known = known
        return orderedPeople().filter { it.accountId in known }
    }

    // ---- People ----

    fun toggle(id: Long?) {
        val ticked = isTicked(id)
        val edit = data.edit.takeUnless { ticked && it != null && it.accountId == id }
        data = when {
            id == null && ticked && mode == BillMode.PAID -> handedOver()?.copy(edit = edit) ?: return
            id == null -> data.copy(me = if (ticked) null else ShareRule.Equal, edit = edit)
            ticked -> data.copy(people = data.people.filter { it.accountId != id }, edit = edit)
            else -> data.copy(people = data.people + SplitPerson(id, if (addsUp) DebtTransfer.part(base) else ShareRule.Equal), order = (data.order + id).distinct())
        }
        if (mode == BillMode.PAID && data.me == null && !canDoWithoutFirst()) data = data.copy(me = ShareRule.Equal)
        // Without a part of mine to go by, the amount has to be typed.
        if (addsUp && !ticked && base.amountMinor == 0L) open(id)
    }

    /** An added part of 0. */
    private val nothing: ShareRule get() = DebtTransfer.part(Money.zero(base.currency))

    /** One of the ticked accounts has the bill's currency, or a single one pays everything in its own. */
    private fun canDoWithoutFirst(): Boolean {
        val people = visiblePeople()
        return people.size == 1 || people.any { known[it.accountId]?.currency == base.currency }
    }

    /**
     * Without the first account. The bill keeps its currency, so one that has it takes over; a single one in another
     * currency pays everything. Whoever it is gets what the set parts leave. Null when nobody can.
     */
    private fun handedOver(): SplitSheetData? {
        if (!canDoWithoutFirst()) return null
        val people = visiblePeople()
        val next = people.firstOrNull { known[it.accountId]?.currency == base.currency } ?: people.single()
        if (people.any { it.rule == ShareRule.Equal }) return data.copy(me = null)
        return data.copy(me = null, people = data.people.map { if (it.accountId == next.accountId) it.copy(rule = ShareRule.Equal) else it })
    }

    /** Ticks someone found by name and moves them up to the ticked ones, where they can be seen. */
    fun tickFound(id: Long) {
        if (!isTicked(id)) toggle(id)
        val ticked = data.people.map { it.accountId }.toSet() - id
        val last = data.order.indexOfLast { it in ticked }
        val rest = data.order - id
        data = data.copy(order = rest.toMutableList().apply { add((last + 1).coerceAtMost(size), id) })
    }

    fun add(person: NewDebt) {
        data = data.copy(newDebts = data.newDebts + person, order = data.order + person.id)
        tickFound(person.id)
    }

    // ---- The keypad ----

    /** Opens the keypad for a ticked share. */
    fun open(id: Long?) {
        if (!isTicked(id)) return
        val unit = if (ruleOf(id) is ShareRule.Percent) ShareUnit.PERCENT else ShareUnit.MONEY
        data = data.copy(edit = ShareEdit(id, unit = unit))
    }

    fun close() {
        data = data.copy(edit = null)
    }

    /** The amount a running calculation started from; null without one. */
    internal val calculationStart: String? get() = data.undo?.text

    /** Remembers the edited share before a calculation changes it. Only the first call counts: a rotation repeats it. */
    internal fun beginCalculation(text: String) {
        val id = (data.edit ?: return).accountId
        if (data.undo != null) return
        val rule = ruleOf(id) ?: return
        data = data.copy(undo = ShareUndo(id, text, rule, data.people.find { it.accountId == id }?.recorded))
    }

    internal fun endCalculation() {
        if (data.undo != null) data = data.copy(undo = null)
    }

    /** Puts the share back as it was: the calculation ended in an error. Someone unticked meanwhile stays unticked. */
    internal fun undoCalculation() {
        val undo = data.undo ?: return
        data = data.copy(
            me = if (undo.accountId == null && data.me != null) undo.rule else data.me,
            people = data.people.map { if (it.accountId == undo.accountId) it.copy(rule = undo.rule, recorded = undo.recorded) else it },
            edit = data.edit?.let { if (it.accountId == undo.accountId) it.copy(typed = null) else it },
            undo = null,
        )
    }

    /** The number being edited, in major units or percent. */
    fun editText(rates: RateTable): String {
        val edit = data.edit ?: return ""
        edit.typed?.let { return it }
        val split = resolve(rates)
        val share = split.people.find { it.accountId == edit.accountId }
        if (edit.target == ShareTarget.RECORDED) return share?.recorded?.toPlainString().orEmpty()
        val rule = ruleOf(edit.accountId)
        val money = share?.share ?: split.mine
        return when {
            edit.unit == ShareUnit.PERCENT -> (rule as? ShareRule.Percent)?.value?.toPlainString() ?: percentOf(money)
            rule is ShareRule.Exact -> rule.amount.toPlainString()
            else -> money.toPlainString()
        }
    }

    /** Sets the rule of the edited share with one tap. */
    fun setRule(rule: ShareRule) {
        val edit = data.edit ?: return
        write(edit.accountId, rule, edit.copy(typed = null))
    }

    /** Changes only what the next digits mean. */
    fun setUnit(unit: ShareUnit) {
        val edit = data.edit ?: return
        data = data.copy(edit = edit.copy(unit = unit, typed = null))
    }

    fun setTarget(target: ShareTarget) {
        val edit = data.edit ?: return
        if (edit.target != target) data = data.copy(edit = edit.copy(target = target, typed = null))
    }

    /**
     * The keypad's text after a key. An emptied share is an equal one again, an added one is nothing; an emptied debt amount
     * has to be typed.
     */
    fun onText(text: String, rates: RateTable) {
        val edit = data.edit ?: return
        val value = text.removeSuffix(".").toBigDecimalOrNull()?.toPlainString()
        val typed = edit.copy(typed = text)
        if (edit.target == ShareTarget.RECORDED) {
            val id = edit.accountId ?: return
            val share = resolve(rates).people.first { it.accountId == id }
            val money = moneyOf(value, known.getValue(id).currency)
            writeRecorded(share, typed) { Recorded.Typed(money, share.share, it) }
            return
        }
        val rule = when {
            addsUp -> DebtTransfer.part(moneyOf(value, base.currency))
            value == null -> ShareRule.Equal
            edit.unit == ShareUnit.PERCENT -> ShareRule.percent(value)
            else -> ShareRule.exact(value, base)
        }
        write(edit.accountId, rule, typed)
    }

    private fun moneyOf(value: String?, currency: Currency) =
        Money(BigDecimal(value ?: "0").movePointRight(currency.scale).setScale(0, RoundingMode.DOWN).toLong(), currency)

    /** Back to the amount at the rate: the one saved with the share, or the latest. */
    fun useRate(rates: RateTable) {
        val edit = data.edit ?: return
        val share = resolve(rates).people.find { it.accountId == edit.accountId } ?: return
        writeRecorded(share, edit.copy(typed = null)) { it }
    }

    /** What [useRate] would record; null without a rate. */
    fun amountAtRate(id: Long, rates: RateTable): Money? {
        val share = resolve(rates).people.find { it.accountId == id } ?: return null
        val currency = known[id]?.currency ?: return null
        return SplitCalculator.convert(share.share, currency, savedRate(id), rates)?.first
    }

    fun ruleOf(id: Long?): ShareRule? = if (id == null) data.me ?: ShareRule.Equal.takeIf { isTicked(null) } else data.people.find { it.accountId == id }?.rule

    private fun savedRate(id: Long): Recorded.AtRate? = when (val recorded = data.people.find { it.accountId == id }?.recorded) {
        is Recorded.AtRate -> recorded
        is Recorded.Typed -> recorded.rate
        null -> null
    }

    private fun write(id: Long?, rule: ShareRule, edit: ShareEdit) {
        data = if (id == null) {
            data.copy(me = rule, edit = edit)
        } else {
            data.copy(people = data.people.map { if (it.accountId == id) it.copy(rule = rule) else it }, edit = edit)
        }
    }

    private fun writeRecorded(share: ResolvedShare, edit: ShareEdit, recorded: (Recorded.AtRate?) -> Recorded?) {
        val value = recorded(savedRate(share.accountId))
        data = data.copy(people = data.people.map { if (it.accountId == share.accountId) it.copy(recorded = value) else it }, edit = edit)
    }

    private fun percentOf(money: Money): String =
        if (base.amountMinor == 0L) "" else {
            (money.amountMinor.toBigDecimal() * BigDecimal(100))
                .divide(base.amountMinor.toBigDecimal(), PERCENT_SCALE, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString()
        }

    companion object {
        /** Decimals of a typed percentage. */
        const val PERCENT_SCALE = 2

        /** Keeps what was set and typed over a rotation and a restart of the app. */
        fun saver(base: Money, accounts: List<Account>, mode: BillMode = BillMode.SHARED): Saver<SplitSheetState, Any> = listSaver(
            save = { it.data.toList() },
            restore = { SplitSheetState(base, accounts, dataOf(it), mode) },
        )
    }
}

// ---- Saved form: plain strings, one list per part ----

private fun SplitSheetData.toList(): List<Any> = listOf(
    me?.save().orEmpty(),
    ArrayList(people.map { arrayListOf(it.accountId.toString(), it.rule.save(), it.recorded?.save().orEmpty()) }),
    ArrayList(order.map { it.toString() }),
    ArrayList(newDebts.map { arrayListOf(it.id.toString(), it.name, it.currency.code, it.color.toString()) }),
    edit?.let { arrayListOf(it.accountId?.toString().orEmpty(), it.target.name, it.unit.name, it.typed.orEmpty(), (it.typed != null).toString()) }
        ?: arrayListOf<String>(),
    undo?.let { arrayListOf(it.accountId?.toString().orEmpty(), it.text, it.rule.save(), it.recorded?.save().orEmpty()) } ?: arrayListOf<String>(),
)

@Suppress("UNCHECKED_CAST")
private fun dataOf(saved: List<Any>): SplitSheetData {
    val edit = saved[4] as List<String>
    val undo = saved[5] as List<String>
    return SplitSheetData(
        me = (saved[0] as String).ifEmpty { null }?.let(::ruleFrom),
        people = (saved[1] as List<List<String>>).map { (id, rule, recorded) ->
            SplitPerson(id.toLong(), ruleFrom(rule), recorded.ifEmpty { null }?.let(::recordedFrom))
        },
        order = (saved[2] as List<String>).map { it.toLong() },
        newDebts = (saved[3] as List<List<String>>).map { (id, name, currency, color) ->
            NewDebt(id.toLong(), name, CurrencyRegistry.get(currency), color.toLong())
        },
        edit = if (edit.isEmpty()) null else {
            ShareEdit(edit[0].toLongOrNull(), ShareTarget.valueOf(edit[1]), ShareUnit.valueOf(edit[2]), edit[3].takeIf { _ -> edit[4].toBoolean() })
        },
        undo = if (undo.isEmpty()) null else {
            ShareUndo(undo[0].toLongOrNull(), undo[1], ruleFrom(undo[2]), undo[3].ifEmpty { null }?.let(::recordedFrom))
        },
    )
}
