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
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ResolvedShare
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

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
)

/**
 * State of the split sheet: who shares a bill of [total] and how each share was set. It only edits rules; every amount
 * comes from [SplitCalculator]. [accounts] are the debts that may be ticked, in the order to show them.
 */
@Stable
class SplitSheetState internal constructor(val total: Money, accounts: List<Account>, data: SplitSheetData) {

    constructor(total: Money, initial: SplitDraft?, accounts: List<Account>) : this(
        total,
        accounts,
        SplitSheetData(
            me = if (initial == null) ShareRule.Equal else initial.me,
            people = initial?.people.orEmpty(),
            order = (initial?.people.orEmpty().map { it.accountId } + accounts.map { it.id }).distinct(),
        ),
    )

    /** Follows the accounts while the sheet is open. */
    var accounts: List<Account> by mutableStateOf(accounts)

    private var data by mutableStateOf(data)

    val edit: ShareEdit? get() = data.edit

    /** People created here; they exist only when the bill is saved. */
    val newDebts: List<NewDebt> get() = data.newDebts

    private val known: Map<Long, Account> get() = (accounts + newDebts.map { it.toAccount() }).associateBy { it.id }

    /** The ticked people as they were at the start, then the others. */
    val rows: List<Account>
        get() {
            val known = known
            return data.order.mapNotNull { known[it] } + accounts.filter { it.id !in data.order }
        }

    fun isTicked(id: Long?): Boolean = if (id == null) data.me != null else data.people.any { it.accountId == id }

    fun resolve(rates: RateTable): ResolvedSplit {
        val known = known
        return SplitCalculator.resolve(draft(), total, { known[it]?.currency ?: total.currency }, rates)
    }

    /** What the sheet gives back: null when nobody else is ticked. */
    fun result(rates: RateTable): SplitDraft? =
        if (data.people.isEmpty()) null else draft().copy(me = resolve(rates).myRule)

    /** The people in the order of the rows: the first of them gets the rounding when I am not in the split. */
    private fun draft() = SplitDraft(data.me, data.people.sortedBy { data.order.indexOf(it.accountId) })

    // ---- People ----

    fun toggle(id: Long?) {
        val ticked = isTicked(id)
        val edit = data.edit.takeUnless { ticked && it != null && it.accountId == id }
        data = when {
            id == null -> data.copy(me = if (ticked) null else ShareRule.Equal, edit = edit)
            ticked -> data.copy(people = data.people.filter { it.accountId != id }, edit = edit)
            else -> data.copy(people = data.people + SplitPerson(id), order = (data.order + id).distinct())
        }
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

    /** The share of [id] as it is, to be put back by the returned function when a calculation ends in an error. */
    internal fun keepShare(id: Long?): () -> Unit {
        val me = data.me
        val person = data.people.find { it.accountId == id }
        return {
            data = data.copy(
                me = if (id == null) me else data.me,
                people = data.people.map { if (it.accountId == id && person != null) person else it },
                edit = data.edit?.let { if (it.accountId == id) it.copy(typed = null) else it },
            )
        }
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

    /** The keypad's text after a key. An emptied share is an equal one again; an emptied debt amount has to be typed. */
    fun onText(text: String, rates: RateTable) {
        val edit = data.edit ?: return
        val value = text.removeSuffix(".").toBigDecimalOrNull()?.toPlainString()
        val typed = edit.copy(typed = text)
        if (edit.target == ShareTarget.RECORDED) {
            val id = edit.accountId ?: return
            val share = resolve(rates).people.first { it.accountId == id }
            val currency = known.getValue(id).currency
            val money = Money(BigDecimal(value ?: "0").movePointRight(currency.scale).setScale(0, RoundingMode.DOWN).toLong(), currency)
            writeRecorded(share, typed) { Recorded.Typed(money, share.share, it) }
            return
        }
        val rule = when {
            value == null -> ShareRule.Equal
            edit.unit == ShareUnit.PERCENT -> ShareRule.percent(value)
            else -> ShareRule.exact(value, total)
        }
        write(edit.accountId, rule, typed)
    }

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

    fun ruleOf(id: Long?): ShareRule? = if (id == null) data.me else data.people.find { it.accountId == id }?.rule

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
        if (total.amountMinor == 0L) "" else {
            (money.amountMinor.toBigDecimal() * BigDecimal(100))
                .divide(total.amountMinor.toBigDecimal(), PERCENT_SCALE, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString()
        }

    companion object {
        /** Decimals of a typed percentage. */
        const val PERCENT_SCALE = 2

        /** Keeps what was set and typed over a rotation and a restart of the app. */
        fun saver(total: Money, accounts: List<Account>): Saver<SplitSheetState, Any> = listSaver(
            save = { it.data.toList() },
            restore = { SplitSheetState(total, accounts, dataOf(it)) },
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
)

@Suppress("UNCHECKED_CAST")
private fun dataOf(saved: List<Any>): SplitSheetData {
    val edit = saved[4] as List<String>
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
    )
}

private fun Money.save() = "$amountMinor ${currency.code}"
private fun moneyFrom(minor: String, code: String) = Money(minor.toLong(), CurrencyRegistry.get(code))

private fun ShareRule.save(): String = when (this) {
    ShareRule.Equal -> "EQUAL"
    is ShareRule.Fraction -> "PART $parts"
    is ShareRule.Percent -> "PERCENT ${value.toPlainString()}"
    is ShareRule.Exact -> "EXACT ${amount.toPlainString()} ${total.save()}"
}

private fun ruleFrom(text: String): ShareRule {
    val parts = text.split(' ')
    return when (parts[0]) {
        "PART" -> ShareRule.Fraction(parts[1].toInt())
        "PERCENT" -> ShareRule.percent(parts[1])
        "EXACT" -> ShareRule.exact(parts[1], moneyFrom(parts[2], parts[3]))
        else -> ShareRule.Equal
    }
}

private fun Recorded.save(): String = when (this) {
    is Recorded.AtRate -> "RATE ${from.code} ${rate.toPlainString()} $date"
    is Recorded.Typed -> "TYPED ${money.save()} ${share.save()}" + rate?.let { " " + it.save() }.orEmpty()
}

private fun recordedFrom(text: String): Recorded {
    val parts = text.split(' ')
    fun rate(at: Int) = Recorded.AtRate(currency(parts[at]), BigDecimal(parts[at + 1]), LocalDate.parse(parts[at + 2]))
    return if (parts[0] == "RATE") {
        rate(1)
    } else {
        Recorded.Typed(moneyFrom(parts[1], parts[2]), moneyFrom(parts[3], parts[4]), if (parts.size > 5) rate(6) else null)
    }
}

private fun currency(code: String): Currency = CurrencyRegistry.get(code)
