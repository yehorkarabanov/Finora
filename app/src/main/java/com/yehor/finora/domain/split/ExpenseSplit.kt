package com.yehor.finora.domain.split

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.RateTable

/** A saved share of one person. */
data class ExpenseShare(
    val account: Account,
    /** In the currency of the account that paid the expense. */
    val share: Money,
    /** What the debt got, in its own currency. */
    val recorded: Money,
    val rule: ShareRule,
    /** Set only when [recorded] was converted: from the bill's currency. */
    val rate: Recorded.AtRate?,
    /** [share] in the bill's currency, when a part of a payment was paid in another one. */
    val billShare: Money? = null,
)

/** How a saved expense was shared: [mine] is what counts as spending, [shares] went to the debts. */
data class ExpenseSplit(val total: Money, val mine: Money, val myRule: ShareRule?, val shares: List<ExpenseShare>) {

    /**
     * The split for editing. It always gives the saved amounts for the saved total: a share whose rule no longer does
     * (another debt was deleted since) counts as typed, and what is left is mine.
     */
    fun toDraft(): SplitDraft {
        val people = shares.map { share ->
            val atRate = share.rate?.takeIf { SplitCalculator.convert(share.share, share.recorded.currency, it, RateTable.EMPTY)?.first == share.recorded }
            val sameCurrency = share.recorded.currency == share.share.currency
            SplitPerson(share.account.id, share.rule, if (sameCurrency) null else atRate ?: Recorded.Typed(share.recorded, share.share))
        }
        val draft = SplitDraft(myRule, people)
        val currencies = shares.associate { it.account.id to it.recorded.currency }
        val resolved = SplitCalculator.resolve(draft, total, currencies::getValue, RateTable.EMPTY)
        val unchanged = resolved.mine == mine && resolved.people.map { it.share } == shares.map { it.share }
        return if (unchanged) {
            draft
        } else {
            SplitDraft(ShareRule.Equal, people.zip(shares) { person, share -> person.copy(rule = ShareRule.exact(share.share, total)) })
        }
    }

    /**
     * The split for a copy of the expense, or null when nobody is left: only active debts can be shared with, and an
     * amount that was converted is converted again at the latest rate.
     */
    fun toNewDraft(): SplitDraft? {
        val allowed = shares.map { it.account }
            .filter { it.status == AccountStatus.ACTIVE && it.type == AccountType.DEBT }
            .map { it.id }
        val draft = toDraft()
        val people = draft.people.filter { it.accountId in allowed }.map { it.atLatestRate() }
        return if (people.isEmpty()) null else draft.copy(people = people)
    }
}

/** What a save writes for one person. */
data class ShareWrite(
    val accountId: Long,
    /** In the currency of the account that pays the expense. */
    val shareMinor: Long,
    val recordedMinor: Long,
    val rule: ShareRule,
    val rate: Recorded.AtRate?,
    /** The share in the bill's currency; set only on a part of a payment that is paid in another one. */
    val billShareMinor: Long? = null,
)

/** What a save writes for a shared expense: my share and the others' add up to the full amount. */
data class SplitWrite(val myShareMinor: Long, val myRule: ShareRule?, val shares: List<ShareWrite>)

/** The same shares on the accounts that [resolve] gives: a person created with the expense has another id until then. */
fun SplitWrite.withDebtsOn(resolve: (Long) -> Long): SplitWrite = copy(shares = shares.map { it.copy(accountId = resolve(it.accountId)) })

/** Null when nobody else gets a share: then it is an ordinary expense. */
fun ResolvedSplit.toWrite(): SplitWrite? {
    if (sharing.isEmpty()) return null
    return SplitWrite(
        myShareMinor = mine.amountMinor,
        myRule = myRule,
        shares = sharing.map {
            ShareWrite(it.accountId, it.share.amountMinor, requireNotNull(it.recorded).amountMinor, it.rule, it.rate)
        },
    )
}
