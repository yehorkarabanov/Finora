package com.yehor.finora.ui.operations

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.TransferDraftError
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.domain.tag.Tag
import java.time.LocalDate
import java.time.LocalTime

// The details of an operation on their own, whole, without the page around them.

/** The operations worth a look: an ordinary one of every kind, and those with the most to say. */
private enum class Sample { EXPENSE, INCOME, TRANSFER, BILL, EVENT, ERRORS }

@Preview(name = "Details of an expense · light", showBackground = true, widthDp = 380, heightDp = 1000)
@Composable
internal fun ExpenseDetailsLightPreview() = DetailsPreviewContent(Sample.EXPENSE, dark = false)

@Preview(name = "Details of an expense · dark", showBackground = true, widthDp = 380, heightDp = 1000)
@Composable
private fun ExpenseDetailsDarkPreview() = DetailsPreviewContent(Sample.EXPENSE, dark = true)

@Preview(name = "Details of an income · light", showBackground = true, widthDp = 380, heightDp = 1000)
@Composable
internal fun IncomeDetailsLightPreview() = DetailsPreviewContent(Sample.INCOME, dark = false)

@Preview(name = "Details of an income · dark", showBackground = true, widthDp = 380, heightDp = 1000)
@Composable
private fun IncomeDetailsDarkPreview() = DetailsPreviewContent(Sample.INCOME, dark = true)

@Preview(name = "Details of a transfer · light", showBackground = true, widthDp = 380, heightDp = 1300)
@Composable
internal fun TransferDetailsLightPreview() = DetailsPreviewContent(Sample.TRANSFER, dark = false)

@Preview(name = "Details of a transfer · dark", showBackground = true, widthDp = 380, heightDp = 1300)
@Composable
private fun TransferDetailsDarkPreview() = DetailsPreviewContent(Sample.TRANSFER, dark = true)

@Preview(name = "Details, two accounts and a split · light", showBackground = true, widthDp = 380, heightDp = 1500)
@Composable
internal fun BillDetailsLightPreview() = DetailsPreviewContent(Sample.BILL, dark = false)

@Preview(name = "Details, two accounts and a split · dark", showBackground = true, widthDp = 380, heightDp = 1500)
@Composable
private fun BillDetailsDarkPreview() = DetailsPreviewContent(Sample.BILL, dark = true)

@Preview(name = "Details in an event · light", showBackground = true, widthDp = 380, heightDp = 1000)
@Composable
internal fun EventDetailsLightPreview() = DetailsPreviewContent(Sample.EVENT, dark = false)

@Preview(name = "Details in an event · dark", showBackground = true, widthDp = 380, heightDp = 1000)
@Composable
private fun EventDetailsDarkPreview() = DetailsPreviewContent(Sample.EVENT, dark = true)

@Preview(name = "Details with every error · light", showBackground = true, widthDp = 380, heightDp = 1700)
@Composable
internal fun ErrorDetailsLightPreview() = DetailsPreviewContent(Sample.ERRORS, dark = false)

@Preview(name = "Details with every error · dark", showBackground = true, widthDp = 380, heightDp = 1700)
@Composable
private fun ErrorDetailsDarkPreview() = DetailsPreviewContent(Sample.ERRORS, dark = true)

@Composable
private fun DetailsPreviewContent(sample: Sample, dark: Boolean) {
    PreviewTheme(dark) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(FinoraSpacing.lg)) {
            if (sample == Sample.TRANSFER) {
                TransferDetailsBody(previewTransfer(), TransferTarget.SENT, {}, {}, TransferFormActions(), rememberTransferPickerState(), {})
            } else {
                ExpenseIncomeDetailsBody(previewTransaction(sample), ExpenseIncomeActions(), rememberExpenseIncomePickerState(), {}, null)
            }
        }
    }
}

private val usd = CurrencyRegistry.get("USD")
private val pln = CurrencyRegistry.get("PLN")
private val main = previewAccount(1, "Main card", usd)
private val cash = previewAccount(2, "Cash", usd)
private val savings = previewAccount(3, "Savings", pln)
private val denys = previewAccount(4, "Denys", usd, AccountType.DEBT)
private val anna = previewAccount(5, "Anna", usd, AccountType.DEBT)

private fun previewAccount(id: Long, name: String, currency: Currency, type: AccountType = AccountType.BANK) =
    Account(id, name, currency, type, null, null, null, AccountStatus.ACTIVE, 0)

private fun previewCategories(type: CategoryType) = listOf("Food" to "restaurant", "Groceries" to "shopping_cart", "Cafes" to "coffee", "Transport" to "directions_bus", "Home" to "home")
    .mapIndexed { index, (name, icon) -> Category(index + 1L, name, icon, null, type, null, 0) }

private fun previewTransaction(sample: Sample): TransactionEditUiState {
    val income = sample == Sample.INCOME
    val base = TransactionEditUiState(
        kind = if (income) TransactionKind.INCOME else TransactionKind.EXPENSE,
        amountText = if (income) "1250" else "54.45",
        selectedAccountId = main.id,
        accounts = listOf(main, cash, denys, anna).map { PickableAccount(it, false) },
        balances = mapOf(main.id to Money(31_200, usd), cash.id to Money(8_000, usd)),
        categories = previewCategories(if (income) CategoryType.INCOME else CategoryType.EXPENSE),
        selectedCategoryId = 2,
        recentCategoryIds = listOf(1, 2, 3, 4, 5),
        splitPeople = listOf(denys, anna).map { PickableAccount(it, false) },
        time = LocalTime.of(9, 41),
    )
    val several = base.copy(
        payment = SplitDraft(ShareRule.Equal, listOf(SplitPerson(cash.id, ShareRule.Fraction(4)))),
        paymentMain = main,
        paymentAccounts = listOf(PickableAccount(cash, false)),
        split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys.id), SplitPerson(anna.id))),
    )
    return when (sample) {
        Sample.BILL -> several.copy(
            amountText = "90",
            description = "Dinner by the river",
            selectedTagIds = setOf(1),
            allTags = listOf(Tag(1, "Holiday", null, 0)),
        )
        Sample.EVENT -> base.copy(events = listOf(Event(1, "Weekend in the mountains", "A", 0, emptyList(), emptyList())), eventId = 1)
        Sample.ERRORS -> several.copy(
            selectedCategoryId = null,
            date = LocalDate.now().plusDays(2),
            description = "A description that is far too long to be saved with the payment",
            payment = SplitDraft(ShareRule.Equal, listOf(SplitPerson(cash.id, ShareRule.exact("60", Money(5_445, usd))))),
            split = SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys.id, ShareRule.exact("70", Money(5_445, usd))))),
            errors = setOf(
                TransactionDraftError.CATEGORY_MISSING,
                TransactionDraftError.DATE_IN_FUTURE,
                TransactionDraftError.DESCRIPTION_TOO_LONG,
            ),
            isOverflow = true,
        )
        else -> base
    }
}

private fun previewTransfer() = TransferEditUiState(
    sourceAccountId = main.id,
    destAccountId = savings.id,
    sentText = "100",
    receivedText = "372.50",
    receivedLinked = false,
    allAccounts = listOf(main, savings),
    sourceChoices = listOf(PickableAccount(main, false)),
    destChoices = listOf(PickableAccount(savings, false)),
    balances = mapOf(main.id to Money(31_200, usd), savings.id to Money(500_000, pln)),
    categories = previewCategories(CategoryType.TRANSFER).take(2),
    recentCategoryIds = listOf(1, 2),
    errors = setOf(TransferDraftError.CATEGORY_MISSING),
    effectiveRate = TransferFormLogic.effectiveRate("100", "372.50", usd, pln),
    time = LocalTime.of(9, 41),
)
