package com.yehor.finora.ui.operations

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransferItem
import com.yehor.finora.domain.tag.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class RepeatPrefillTest {
    private val usd = CurrencyRegistry.get("USD")
    private val eur = CurrencyRegistry.get("EUR")

    private fun account(id: Long, status: AccountStatus = AccountStatus.ACTIVE, currency: com.yehor.finora.domain.money.Currency = usd) =
        Account(id, "A$id", currency, AccountType.BANK, null, null, null, status, 0)

    private val category = Category(5, "Food", null, null, CategoryType.EXPENSE, null, 0)
    private val tags = listOf(Tag(1, "a", null, 0), Tag(2, "b", null, 0))

    private fun transaction(type: OperationType, minor: Long, account: Account) = TransactionItem(
        id = 1,
        type = type,
        occurredAt = 0L,
        description = "Coffee",
        category = category,
        categoryPath = listOf(category),
        tags = tags,
        entries = listOf(TransactionEntryView(account, Money(minor, account.currency))),
        createdAt = 0,
        updatedAt = 0,
    )

    private fun transfer(source: Account, dest: Account, sent: Money, received: Money) = TransferItem(
        id = 1,
        occurredAt = 0L,
        description = "Move",
        category = category,
        categoryPath = listOf(category),
        tags = tags,
        sourceAccount = source,
        destAccount = dest,
        sentMoney = sent,
        receivedMoney = received,
        createdAt = 0,
        updatedAt = 0,
    )

    @Test fun expenseCarriesTypeAccountCategoryTagsAmountAndDescription() {
        val s = TransactionEditUiState().prefilledFrom(transaction(OperationType.EXPENSE, -1250, account(3)))
        assertEquals(TransactionKind.EXPENSE, s.kind)
        assertEquals(Money(1250, usd).toPlainString(), s.amountText)
        assertEquals(3L, s.selectedAccountId)
        assertEquals(5L, s.selectedCategoryId)
        assertEquals(setOf(1L, 2L), s.selectedTagIds)
        assertEquals("Coffee", s.description)
    }

    @Test fun aDebtIsCopiedLikeAnyAccount() {
        val debt = account(3).copy(type = AccountType.DEBT)
        assertEquals(3L, TransactionEditUiState().prefilledFrom(transaction(OperationType.EXPENSE, -100, debt)).selectedAccountId)
        val s = TransferEditUiState().prefilledFrom(transfer(debt, account(4), Money(100, usd), Money(100, usd)))
        assertEquals(3L to 4L, s.sourceAccountId to s.destAccountId)
    }

    @Test fun incomeKeepsIncomeKind() {
        val s = TransactionEditUiState().prefilledFrom(transaction(OperationType.INCOME, 1250, account(3)))
        assertEquals(TransactionKind.INCOME, s.kind)
    }

    @Test fun dateAndTimeStayAtNow() {
        val d = LocalDate.of(2030, 1, 2)
        val t = LocalTime.of(7, 45)
        val s = TransactionEditUiState(date = d, time = t)
            .prefilledFrom(transaction(OperationType.EXPENSE, -100, account(3)).copy(occurredAt = 1_000_000_000L))
        assertEquals(d, s.date)
        assertEquals(t, s.time)
        assertFalse(s.dateTouched)
    }

    @Test fun archivedAccountIsNotCarriedOver() {
        val s = TransactionEditUiState()
            .prefilledFrom(transaction(OperationType.EXPENSE, -100, account(3, AccountStatus.ARCHIVED)))
        assertNull(s.selectedAccountId)
    }

    @Test fun transferCarriesBothSidesAndAmounts() {
        val sent = Money(10000, usd)
        val received = Money(9200, eur)
        val s = TransferEditUiState().prefilledFrom(transfer(account(1), account(2, currency = eur), sent, received))
        assertEquals(sent.toPlainString(), s.sentText)
        assertEquals(received.toPlainString(), s.receivedText)
        assertEquals(1L, s.sourceAccountId)
        assertEquals(2L, s.destAccountId)
        assertEquals(5L, s.selectedCategoryId)
        assertEquals(setOf(1L, 2L), s.selectedTagIds)
        assertEquals("Move", s.description)
        assertEquals(TransferFormLogic.isLinked(sent, received), s.receivedLinked)
    }

    @Test fun archivedTransferSideIsNotCarriedOver() {
        val m = Money(100, usd)
        val s = TransferEditUiState()
            .prefilledFrom(transfer(account(1), account(2, AccountStatus.ARCHIVED), m, m))
        assertNull(s.destAccountId)
        assertEquals(1L, s.sourceAccountId)
    }
}
