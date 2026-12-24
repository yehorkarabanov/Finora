# Payment From Several Accounts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One bill can be paid from several accounts and is entered, shown and edited as one expense, while each account keeps an ordinary expense of its own.

**Architecture:** A payment is several `EXPENSE` operations tied by one new table, `payment_part`. `PaymentPlanner`, a pure function, turns the accounts' parts and the debts of the whole bill into those expenses; debts go on the main account first, then on the next. Reading joins the parts back into one `TransactionItem`; list queries return one row per payment. Balances and sums need no change, because every part is an ordinary expense.

**Tech Stack:** as in the [split expense plan](2026-12-23-split-expense.md). No new dependencies.

**Spec:** [2026-12-24-payment-from-several-accounts-design.md](../specs/2026-12-24-payment-from-several-accounts-design.md)

## Global Constraints

- Written against the code of shared events (#120). **Start only when it is in master**, then `git merge origin/master` into `feat/split-accounts`.
- Database version 10, an auto-migration that only adds a table. Never `fallbackToDestructiveMigration`.
- An expense from one account is stored, read, listed and summed exactly as today.
- The parts add up to the bill, and my share plus the debts do too, to the minor unit.
- Debts go on the main account; only what doesn't fit goes on the next one, and so on. Never in proportion, never as a choice in the UI.
- All parts have the same date, category, note and tags. Nothing edits a single part.
- Amounts come only from `SplitCalculator`. One sheet body, one keypad, one search field: extract, don't copy.
- The payment sheet never says "share", "me" or "split".
- UI follows `docs/ui-design-system.md`; `DesignSystemBoundaryTest` stays green. No component is declared inside a screen file; a shared one gets its own file, a catalog entry and a line in the document in the same task. Sizes, alpha and text come from tokens.
- Every string goes into `values/strings.xml` and `values-ru/strings.xml` (four plural forms in Russian, formal "вы").
- Commit after every task, by path, no `Co-Authored-By`. No push and no merge without the owner.

**Paths.** `M` = `app/src/main/java/com/yehor/finora`, `T` = `app/src/test/java/com/yehor/finora`, `A` = `app/src/androidTest/java/com/yehor/finora`.

**Commands** (Git Bash, repo root). UNIT and DEVICE below mean these with the class named:

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
./gradlew :app:testDebugUnitTest --tests '*ClassName'
"$ANDROID_HOME/emulator/emulator" -avd Medium_Phone_API_37.0 -read-only -no-window -port 5594   # in the background
ANDROID_SERIAL=emulator-5594 ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.yehor.finora.ClassName
```

Every task: write the tests, see them fail (a compile error counts), implement, see them pass, run the whole
`testDebugUnitTest`, commit.

## Decided here

| Question | Decision |
|---|---|
| Storage | One table, no header row. `payment_id` is the id of the first part's operation when the payment was made; operation ids are never reused. |
| Which record survives an edit | Parts are written over the payment's operations by position. The first keeps its id, so its event and schedule stay attached. |
| Deleting the main account | Its event and its schedule's occurrence move to the next part first. |
| Debts and a part in another currency | Such a part is skipped. Saving is blocked only when the debts don't fit on the parts in the bill's currency. |
| Main account pays 0 | Dropped when the next account has the bill's currency, otherwise saving is blocked. |
| Main account unticked | On "Done" the next ticked account becomes the main one. If its currency differs, typed numbers stay and mean the new one, as when the account of an expense changes today. |
| Chosen accounts: My card and Denys, but not Parents | The row is My card's part plus a line for Denys. The summary agrees: 1000 spent, 1000 paid for Denys. |
| Counts of a breakdown by account | Every account counts its own part. Everywhere else a payment counts once. |
| A debt account whose type changed | One account is never a payer and a share at once: whoever is in the split isn't offered in the payment sheet, and the reverse. |
| "Save and add another" | Keeps the main account and clears the other accounts, as it clears the split. |
| CSV | Last column `payment`, the `payment_id`. The event's name is written on every part. |

## Review Focus

1. **Changing only the note of a saved payment** after a rate changed, a debt was deleted or an account was archived: every balance stays to the cent. (Task 3)
2. **A list filtered by some of the payment's accounts, or by a debt on it,** in all four sort orders and across a page border: exactly one row, with the amount it is sorted by. (Task 5)
3. **The main account of a payment that a schedule created or an event contains is deleted:** both stay attached to what is left. (Task 6)
4. **The main account is unticked or replaced by one in another currency** while amounts are typed and debts are set. (Tasks 2, 9)
5. **A total so small that a part or a debt comes out as 0** (0.01 from three accounts; JPY): nothing with 0 is written, and one part left is an ordinary expense. (Tasks 2, 9)

## File Structure

| File | Responsibility |
|---|---|
| `M/domain/payment/PaymentDraft.kt` (new) | an editable payment: the main account and the rules of the others |
| `M/domain/payment/PaymentPlanner.kt` (new) | parts and debts → the expenses to write, or what stops it |
| `M/domain/payment/Payment.kt` (new) | a saved payment as read, and its way back to a draft |
| `M/data/db/PaymentSql.kt` (new) | "one row per payment" in SQL, the only place that knows it |
| `M/data/db/Entities.kt`, `Daos.kt`, `OperationWithDetails.kt`, `InvariantChecker.kt` | the table, its relations and checks |
| `M/data/repo/OperationRepository.kt` | the only writer of payments |
| `M/data/repo/TransactionItems.kt` | joins the parts into one item |
| `M/domain/operation/TransactionItem.kt`, `SplitView.kt` | the joined item and what a filter leaves of it |
| `M/ui/split/BillParts.kt` (new) | the body shared by both sheets: rows, search, keypad, footer |
| `M/ui/payment/PaymentSheet.kt` (new) | the payment sheet: its words and its result |
| `M/ui/operations/PaymentShelfRow.kt`, `BillProblems.kt` (new) | the form's row for several accounts; warnings shared with the "Split" row |
| `M/designsystem/component/display/InlineMark.kt` (new) | the small icon after a title: recurring, linked |

---

### Task 1: The table

**Files:** `M/data/db/Entities.kt`, `Daos.kt`, `OperationWithDetails.kt`, `FinoraDatabase.kt`, `InvariantChecker.kt`; `M/domain/dataio/DataIoModels.kt` (`KnownSchemas`); `app/schemas/…/10.json` (generated). Test: `A/MigrationV10Test.kt`, `A/PaymentInvariantTest.kt` (new), `T/domain/dataio/KnownSchemasTest.kt`.

**Produces:**

```kotlin
@Entity(tableName = "payment_part", /* operation_id → operation, CASCADE */ indices = [Index(value = ["payment_id", "position"])])
data class PaymentPartEntity(
    @PrimaryKey @ColumnInfo(name = "operation_id") val operationId: Long,
    @ColumnInfo(name = "payment_id") val paymentId: Long,
    /** In the bill's currency, the currency of the main account. The ledger entry has what the account paid. */
    @ColumnInfo(name = "share_minor") val shareMinor: Long,
    val rule: String,
    val rate: String?,
    @ColumnInfo(name = "rate_date") val rateDate: String?,
    /** 0-based; the first one is the main account. */
    val position: Int,
)

interface PaymentDao {
    suspend fun insert(parts: List<PaymentPartEntity>)
    suspend fun partsOf(operationId: Long): List<PaymentPartEntity>   // all parts of its payment by position; empty for an ordinary one
    suspend fun deletePayment(paymentId: Long)                        // the rows only, not the operations
    suspend fun dissolveSingles()                                     // rows whose payment has one part left
}

// OperationWithDetails gets `val part: PartWithPayment? = null`
data class PartWithPayment(@Embedded val part: PaymentPartEntity, /* by payment_id */ val parts: List<PartWithDetails>)
data class PartWithDetails(@Embedded val part: PaymentPartEntity, val entries: List<LedgerEntryEntity>, val split: ExpenseSplitEntity?,
    val shares: List<ExpenseShareEntity>, val occurrences: List<RecurringOccurrenceEntity>, val purchase: PurchaseWithEvent?)
```

`PartWithDetails` must not refer to `OperationWithDetails`: Room rejects a recursive relation. Add `PaymentPartEntity` to `observedEntities` of `page` and `listWithDetails`, and `"payment_part"` to `AnalyticsRepository.invalidations()`.

- [ ] **Step 1: Tests.** `MigrationV10Test.addsAnEmptyTableAndKeepsEverything`, built like `MigrationV9Test`. `PaymentInvariantTest`, built like `SplitInvariantTest`: a correct payment gives no problem, and each of these gives exactly the named one:

| Broken data | Check name |
|---|---|
| one part only | `payment needs several parts` |
| a part on an income | `payment part is not an expense` |
| two parts from one account | `payment account twice` |
| parts with different `occurred_at` or `category_id` | `payment parts differ` |
| `share_minor` 0; a part in the first part's currency whose share isn't the amount paid | `payment part amount` |
| `rate` without `rate_date`, or not a number | `payment rate invalid` |

- [ ] **Step 2:** See them fail.
- [ ] **Step 3:** Implement; `VERSION = 10`, `AutoMigration(from = 9, to = 10)`; put the hash from `10.json` into `KnownSchemas`.
- [ ] **Step 4:** DEVICE `MigrationV10Test`, `PaymentInvariantTest`, `SplitInvariantTest`; UNIT `KnownSchemasTest`. All pass.
- [ ] **Step 5:** Commit "Payments: the table behind them".

### Task 2: The planner

**Files:** `M/domain/payment/PaymentDraft.kt`, `PaymentPlanner.kt`. Test: `T/domain/payment/PaymentPlannerTest.kt`, `PaymentDraftTest.kt`.

**Consumes:** `SplitDraft`, `SplitPerson`, `ResolvedSplit`, `SplitWrite`, `ShareWrite`, `ShareRule`, `Recorded` (`M/domain/split`).

**Produces:**

```kotlin
/** Who pays a bill. In [parts], `me` is the rule of [mainId] and `people` are the other accounts. */
data class PaymentDraft(val mainId: Long, val parts: SplitDraft) {
    /** The next account takes the place of a main one that was unticked. */
    fun normalized(): PaymentDraft
    /** False when one account pays everything. */
    val isSeveral: Boolean
}

/** One expense to write. [shareMinor] is in the bill's currency, [paidMinor] in the account's; both positive. */
data class PartWrite(val accountId: Long, val shareMinor: Long, val paidMinor: Long, val rule: ShareRule, val rate: Recorded.AtRate?, val split: SplitWrite?)

sealed interface PaymentPlan {
    data class Ready(val parts: List<PartWrite>) : PaymentPlan
    data object DebtsDontFit : PaymentPlan
    data object MainPaysNothing : PaymentPlan
}

object PaymentPlanner {
    /** [paid] and [debts] are both resolved for the whole bill, without an excess or a missing amount. */
    fun plan(mainId: Long, paid: ResolvedSplit, debts: ResolvedSplit?, currencyOf: (Long) -> Currency): PaymentPlan
    /** Puts [split] of the whole bill on [parts]; null when it doesn't fit on those in [inBillCurrency]. */
    fun distribute(parts: List<PartWrite>, inBillCurrency: Set<Long>, split: SplitWrite?): List<PartWrite>?
}
```

`distribute` walks the shares in order and fills the parts in order. A share cut by the end of a part is recorded in proportion, rounded down, and its last piece gets what is left, so the pieces add up to `recordedMinor`; if a piece would record 0, the result is null. A part without debts has `split = null`; one with debts has `myShareMinor` = the rest of the part and the bill's `myRule`.

- [ ] **Step 1: Tests.** All in PLN minor units, accounts Parents = 1, Card = 2, Cash = 3, debts Denys = 4, Anna = 5:

| Test | Input | Expected parts |
|---|---|---|
| `rentWithADebt` | 400000, Card ¼, Denys exact 100000 | Parents 300000 with my 200000 + Denys 100000; Card 100000, no split |
| `whatDoesNotFitGoesToTheNext` | the same, Denys 350000 | Parents my 0 + Denys 300000; Card my 50000 + Denys 50000 |
| `severalDebtsFillInOrder` | 18000: Parents 10000, Card 8000; Denys 6000, Anna 6000 | Parents my 0 + Denys 6000 + Anna 4000; Card my 6000 + Anna 2000 |
| `aThirdOfAHundred` | 10000 equally from three | 3334, 3333, 3333 |
| `aCutShareInAnotherCurrency` | Denys in EUR, share 350000 recorded 81967 | 70257 and 11710 |
| `aForeignPartIsSkipped` | Card in EUR, Cash in PLN, debts above Parents | the overflow is on Cash |
| `debtsThatOnlyFitAForeignPart` | Card in EUR, no Cash | `DebtsDontFit` |
| `zeroPartsAreDropped` | 1 from three equally | one part, Parents 1 |
| `mainPaysNothing` | Card exact 400000 | Card only; with Card in EUR `MainPaysNothing` |

`PaymentDraftTest`: `normalized()` promotes the first person with its rule, keeps the others and their typed amounts, and returns the same draft when the main one is ticked; one person left makes `isSeveral` false.

- [ ] **Step 2:** See them fail. **Step 3:** Implement. **Step 4:** UNIT `PaymentPlannerTest`, `PaymentDraftTest` pass.
- [ ] **Step 5:** Commit "Payments: which account pays what".

### Task 3: Writing

**Files:** `M/data/repo/OperationRepository.kt`, `TransactionRepository.kt`; `M/domain/operation/TransactionDraft.kt`. Test: `A/PaymentFixture.kt`, `A/PaymentRepositoryTest.kt` (new).

**Consumes:** `PartWrite`, `PaymentPlanner.distribute`, `PaymentDao`.

**Produces:**

```kotlin
// TransactionDraft: the accounts when there are several; then accountId is the first one, amountMinor the bill and split null.
val parts: List<PartWrite> = emptyList()

// OperationRepository
suspend fun insertPayment(parts: List<PartWrite>, occurredAt: Long, categoryId: Long?, description: String?, tagIds: Set<Long>,
    newTagNames: List<String>, moveOpeningBalanceBack: Boolean = false, now: Long = System.currentTimeMillis()): Long   // the first part's id
/** Makes the expense or payment that [id] is a part of into [parts]; one part makes it ordinary. The first operation keeps its id. */
suspend fun updatePayment(id: Long, parts: List<PartWrite>, /* the same fields */ confirmCurrencyChange: Boolean = false)
```

`TransactionRepository.create` and `update` choose by `draft.parts`; `update` with one account goes through `updatePayment` when the operation is a part. `deleteOperation(id)` deletes every part. `setSplit(id, split)` distributes over all parts and throws `InvariantViolationException` when it doesn't fit. Everything runs in one `withTransaction`. An archived account is accepted when it was in the payment before. The currency question (T12) is asked only when the first part's currency changes.

`PaymentFixture`: Parents 1250000, My card 640000 (PLN), Denys, category Rent; `suspend fun rent(denys: Long = 0): Long` writes the example.

- [ ] **Step 1: Tests** in `PaymentRepositoryTest`; every test ends with `InvariantChecker.check(db) == emptyList()`:
  - `rentTakesFromBothAccounts`: balances 950000 and 540000; `rent(denys = 100000)` also gives Denys 100000.
  - `editingOnlyTheNoteKeepsEveryBalance`, also after a new rate, after another debt was deleted and after My card was archived.
  - `oneAccountBecomesSeveralAndBack`: the first operation keeps its id; no `payment_part` is left at the end; tags and the note are on every part.
  - `aThirdAccountIsAddedAndTheSecondRemoved`: three operations, then two; the balance of the removed account is back.
  - `deletingAnyPartDeletesThePayment`: all balances back, for the id of either part.
  - `nothingIsWrittenWhenOnePartFails`: an archived new account throws; balances and row counts are unchanged.
  - `everyPartRespectsItsOpeningBalance`: `OpeningBalanceOrderException`, and with `moveOpeningBalanceBack` it saves.
  - `aSplitSetFromOutsideIsSpreadOverTheParts`: `setSplit` with 350000 for Denys gives him 350000 on two operations.
- [ ] **Step 2:** See them fail. **Step 3:** Implement. **Step 4:** DEVICE `PaymentRepositoryTest`, `SplitExpenseRepositoryTest`, `EventRepositoryTest` pass.
- [ ] **Step 5:** Commit "Payments: written together or not at all".

### Task 4: Reading a payment as one item

**Files:** `M/domain/payment/Payment.kt`; `M/domain/operation/TransactionItem.kt`, `SplitView.kt`; `M/data/repo/TransactionItems.kt`; `M/domain/event/Event.kt` (`MyPurchase.total`). Test: `T/domain/operation/PaymentViewTest.kt`, `T/domain/operation/SplitViewTest.kt`, `T/domain/payment/PaymentTest.kt`, `A/PaymentRepositoryTest.kt`.

**Produces:**

```kotlin
data class PaymentPart(val operationId: Long, val account: Account, /* bill's currency */ val share: Money, /* own currency, positive */ val paid: Money,
    val rule: ShareRule, val rate: Recorded.AtRate?, val split: ExpenseSplit?)

/** [parts] are the ones shown: all, or the chosen accounts' ones. [bill] and [accounts] are always the whole payment's. */
data class Payment(val id: Long, val bill: Money, val accounts: List<Account>, val parts: List<PaymentPart>) {
    fun toDraft(): PaymentDraft
    /** For a copy: without archived accounts and debts, converted amounts converted anew; null when fewer than two accounts are left. */
    fun toNewDraft(): PaymentDraft?
}

// TransactionItem
val payment: Payment? = null
/** The full positive amount the row stands for: one shown part in its own currency, several in the bill's. */
val total: Money
/** What a list filtered by [accountIds] shows of the item; an item without a payment is returned as it is. */
fun TransactionItem.shownFor(accountIds: Set<Long>): TransactionItem

// SplitView.Shares: `payer: Account` becomes `payers: List<Account>`
```

A joined item has the id of the first part, the entries of every part, `split` merged per person over the parts (share and recorded amount summed, rule read against the whole bill), and the schedule and event of whichever part has them. Replace every `-item.payer.money` / `payer.money` that means "the whole bill" with `total`: `SplitView.kt`, `Event.kt`, `TransactionEditViewModel.prefilledFrom` and `applySource`, `TransactionItems.mapToSplit`.

- [ ] **Step 1: Tests.** `PaymentViewTest`, for the rent with Denys's 100000 on Parents:

| `accountIds` | total | parts | mine | shares |
|---|---|---|---|---|
| none, or Parents + Card | 400000 | both | 300000 | Denys 100000 |
| Card | 100000 | Card | (no split) | |
| Parents | 300000 | Parents | 200000 | Denys 100000 |
| Denys | `SplitView.Shares`: sum 100000, paid 400000, payers Parents and Card | | | |
| Card + Denys | 100000 | Card | 100000 | Denys 100000 |

  `dayAmount` is −300000, −100000, −200000, null, −100000 in that order. A single shown part in EUR gives its amount in EUR. `PaymentTest`: `toDraft()` resolved for the saved bill gives the saved parts, also when a rate or a rule no longer does (then they are typed). `PaymentRepositoryTest.anyPartOpensTheWholePayment`: `item(id)` is equal for both ids. `SplitViewTest` keeps its cases.
- [ ] **Step 2:** See them fail. **Step 3:** Implement. **Step 4:** UNIT `PaymentViewTest`, `PaymentTest`, `SplitViewTest`, `EventTest`; DEVICE `PaymentRepositoryTest` pass.
- [ ] **Step 5:** Commit "Payments: read as one item".

### Task 5: One row and one operation

**Files:** `M/data/db/PaymentSql.kt`, `TransactionQuery.kt`, `AnalyticsQuery.kt`, `Daos.kt`. Test: `A/PaymentListTest.kt`, `A/PaymentTotalsTest.kt` (new), `A/AnalyticsPlanTest.kt`, `T/data/db/TransactionQueryTest.kt`, `AnalyticsQueryTest.kt`.

**Produces:**

```kotlin
internal object PaymentSql {
    /** True for an operation that is no part, and for the first part that has an entry on one of [accountIds] (any part when empty). */
    fun listedOnce(accountIds: Collection<Long>, args: MutableList<Any>): String
    /** [listedOnce] among the parts that count as my spending. */
    fun countedOnce(accountIds: Collection<Long>, args: MutableList<Any>): String
    /** The ids of the operations behind the row of `o`: itself, or every part. */
    const val ROW_OPERATIONS: String
    /** The same value for every part of a payment, for COUNT(DISTINCT …) without a filter. */
    const val COUNT_KEY: String
}
```

| Query | Change |
|---|---|
| `TransactionQuery.build`, `buildCount` | `listedOnce`. Not in `buildWhereClauses`: analytics and the export need every part. |
| amount filter and amount order | An expense's amount is the sum of the chosen accounts' paying entries over `ROW_OPERATIONS`; when only debts are chosen, the sum of their entries. Transfers and incomes keep `MAX`. |
| `buildSummary` | sums as they are; `countedEntry` also needs `listedOnce` |
| `byCategory`, `byTag`, `byBucket`, `directTotals` | sums as they are; the count only takes `countedOnce` operations. `byAccount` keeps its count. |
| `CategoryDao.operationCount`, tag `usageCount` (both), `SplitDao.shareCount` | `COUNT(DISTINCT COUNT_KEY)` |
| `latestAccountId` | skips a part that has an earlier one |
| `RecurringDao.amountsOf` | the bill for a part of a payment |

- [ ] **Step 1: Tests.** `PaymentListTest` writes the rent, an expense of 3500 and one of 500 from each of the two accounts, and 60 small ones (a page holds 50):
  - `oneRowInEverySorting`: in all four orders the payment appears once over all pages; by amount it is above 3500, and below it when filtered by Parents or Card.
  - `oneRowForEveryChoiceOfAccounts`: none, Parents, Card, both, Denys, Card + Denys.
  - `theAmountFilterUsesTheRowsAmount`: 4000 to 4000 finds it without accounts and not with Card; 1000 to 1000 the other way round.
  - `recentTakesOnePlace`: `observeRecent(limit = 2)` has the payment and one more.
  - `theNextExpenseStartsWithTheMainAccount`: `defaultAccountId()` is Parents.

  `PaymentTotalsTest`: spending is 300000 by category, tag and bucket with count 1; by account 200000 and 100000; with Denys 350000 it is 0 and 50000, count 1; the summary for Card + Denys is 100000 spent and 100000 paid for debts, count 1; a payment in two currencies counts 1 over all currencies; Rent's `operationCount` and the tag's `usageCount` are 1.

  `AnalyticsPlanTest`: the date-ordered page still walks its index, with no scan of `payment_part`.
- [ ] **Step 2:** See them fail. **Step 3:** Implement. **Step 4:** UNIT `TransactionQueryTest`, `AnalyticsQueryTest`; DEVICE `PaymentListTest`, `PaymentTotalsTest`, `SplitTotalsTest`, `AnalyticsPlanTest` pass.
- [ ] **Step 5:** Commit "Payments: one row, one operation".

### Task 6: Deleting accounts, events, CSV

**Files:** `M/data/repo/AccountRepository.kt`, `EventRepository.kt`; `M/domain/account/AccountDeletion.kt`; `M/ui/accounts/AccountDeleteDialog.kt`; `M/domain/event/EventSplitPlan.kt` (`EventSplitPlanner`, `PlanProblem`), `M/ui/events/EventSplitScreen.kt`; `M/data/dataio/CsvExporter.kt`, `M/domain/dataio/CsvFormat.kt`; strings. Test: `A/PaymentAccountDeletionTest.kt`, `A/PaymentExportTest.kt`, `A/PaymentEventTest.kt` (new), `A/…/AccountDeleteDialogTest.kt`, `T/domain/event/EventSplitPlannerTest.kt`, `T/domain/dataio/CsvFormatTest.kt`.

**Produces:** `AccountDeletion.deletedParts: Int = 0` (not counted in `deletedOther`); `EventRepository.setEvent`, `eventOf` accept any part and store the first one; `PaymentDao.moveLinksTo(fromOperationId, toOperationId)` for the event purchase and the occurrence; `data object DebtsDontFit : PlanProblem`; CSV header `"payment"` last.

- [ ] **Step 1: Tests.**
  - `deletingTheCardLeavesAnOrdinaryExpense`: Parents 300000 and Denys 100000 unchanged, no `payment_part`, `deletionOf(card)` has `deletedParts == 1`, `deletedOther == 0`, no balance changes.
  - `deletingTheMainAccountTakesItsDebtsAlong`: Card keeps 100000, Denys is 0, and `deletionOf(parents).balanceChanges` is Denys −100000.
  - `threeAccountsStayAPaymentOfTwo`.
  - `theEventAndTheScheduleSurviveTheMainAccount`: `event_purchase.operation_id` and the occurrence point to the card's expense, which has the event's mark.
  - `deletingADebtOnTwoParts`: `keptExpenses == 1`, my spending is the whole bill.
  - `aPaymentIsOnePurchase`: added to an event through either part its total is 400000; splitting it writes Denys's debt over the parts; `takeBack` removes it.
  - `debtsThatDontFitStopThePurchase` (planner), shown on the split page.
  - `everyPartIsARowWithThePaymentsId`: `amount` and `my_share` add up to −400000 and −300000; the event's name is on both rows; an ordinary expense has an empty `payment`.
  - The dialog shows the new line.
- [ ] **Step 2:** See them fail.
- [ ] **Step 3:** Implement. String `account_delete_parts` (plural): "%d expense stays without this account's part." / "%d расход останется без части этого счёта." (few: "расхода останутся", many: "расходов останутся", other: "расхода останется").
- [ ] **Step 4:** The tests above, `SplitAccountDeletionTest`, `SplitExportTest`, `EventRepositoryTest` pass.
- [ ] **Step 5:** Commit "Payments: accounts, events and the export".

### Task 7: One body for both sheets

A refactoring: `SplitSheetTest`, `SplitSheetStateTest` and `EventSplitScreenTest` pass **without a change to them**.

**Files:** `M/ui/split/BillParts.kt` (new), `SplitSheet.kt`, `ShareKeypad.kt`; `M/ui/operations/BillProblems.kt` (new), `SplitShelfRow.kt`; `docs/ui-design-system.md`.

**Produces:**

```kotlin
/** The words of a sheet that divides a bill. Its rows, keypad and rules are the same for every one. */
@Immutable
internal class BillPartsText(
    val title: String, val searchHint: String, val footer: String,
    /** Over the keypad, for the first row. */ val first: String,
    /** For the only part left on "Equal"; null keeps "equally". */ val rest: String?,
    /** Over the amount in another currency. */ val recorded: String,
    /** When that amount has to be typed. */ val missing: String,
)

@Composable
internal fun BillPartsContent(
    state: SplitSheetState, text: BillPartsText, footerAmount: Money, data: AccountPickerData, rates: RateTable,
    onDone: () -> Unit, modifier: Modifier = Modifier,
    /** Whose row it is; null draws "Me". */ shownAs: (id: Long?, account: Account?) -> Account? = { _, account -> account },
    /** Null when nobody new can be added. */ adding: NewDebtOption? = null,
)

/** Errors and ⚠ of a divided bill under its row in a form. */
@Composable
internal fun BillProblems(errors: List<String>, warnings: List<String>, modifier: Modifier = Modifier)
@Composable
internal fun billWarnings(split: ResolvedSplit, first: String, names: Map<Long, String>): List<String>
```

- [ ] **Step 1:** Move the body of `SplitSheetContent` into `BillPartsContent` and that of `SharedRow`'s problems into `BillProblems`; `SplitSheetContent` keeps its signature and passes today's strings.
- [ ] **Step 2:** UNIT `SplitSheetStateTest`, `DesignSystemBoundaryTest`; DEVICE `SplitSheetTest`, `SplitShelfRowTest`, `EventSplitScreenTest` pass unchanged.
- [ ] **Step 3:** Commit "Split sheet: its body for any divided bill".

### Task 8: The payment sheet and its way in

**Files:** `M/ui/payment/PaymentSheet.kt` (new), `M/ui/common/AccountPicker.kt`, strings, `docs/ui-design-system.md`. Test: `A/ui/payment/PaymentSheetTest.kt`, `A/ui/common/AccountPickerTest.kt`.

**Consumes:** `BillPartsContent`, `PaymentDraft`, `rememberSplitSheetState`.

**Produces:**

```kotlin
/** Chooses the accounts that pay [total] and how much each. [main] has the first row; [others] are money accounts in the owner's order. */
@Composable
fun PaymentSheet(total: Money, main: Account, initial: SplitDraft?, others: List<PickableAccount>, data: AccountPickerData, rates: RateTable,
    onDone: (PaymentDraft) -> Unit, onDismiss: () -> Unit)          // reports a normalized draft

/** The row that opens it; [note] says why it can't be opened yet. */
class SeveralAccountsOption(val note: String?, val onOpen: () -> Unit)
// AccountPickerContent and AccountSearchColumn get `several: SeveralAccountsOption? = null`, the last row of the Accounts group
```

| String | EN | RU |
|---|---|---|
| `payment_open` | Pay from several accounts | Оплатить с нескольких счетов |
| `payment_title` | Pay %1$s | Оплата %1$s |
| `payment_rest` | the rest | остаток |
| `payment_footer` | Taken from accounts | Спишется со счетов |
| `payment_part_of` | From %1$s | Со счёта %1$s |
| `payment_recorded` | Taken in its currency | Спишется в валюте счёта |
| `payment_missing` | Enter the amount for the account | Введите сумму для счёта |
| `payment_too_much` | The parts exceed the amount by %1$s | Части больше суммы на %1$s |

- [ ] **Step 1: Tests.** `aQuarterFromTheCard`: tick My card, tap its amount, ¼, Done, Done → `PaymentDraft(parents, SplitDraft(Equal, [SplitPerson(card, Fraction(4))]))`, and Parents was labelled "the rest". `untickingTheMainAccountPromotesTheNext`. `noDebtsAndNobodyToAdd`: typing an unknown name offers nothing. `partsAboveTheBillBlockDone`. `aForeignAccountShowsWhatIsTaken`. Picker: the row is last in Accounts, is absent without the option, and shows its note and doesn't open while it has one.
- [ ] **Step 2:** See them fail. **Step 3:** Implement, with light and dark previews. **Step 4:** The tests, `SplitSheetTest` and `DesignSystemBoundaryTest` pass.
- [ ] **Step 5:** Commit "Payments: the sheet".

### Task 9: The form

**Files:** `M/ui/operations/TransactionEditViewModel.kt`, `UnsavedChanges.kt`, `ExpenseIncomePickers.kt`, `ExpenseIncomeDetails.kt`, `TransactionEditScreen.kt`, `EditFormComponents.kt` (`AccountSelectorPill`), `PaymentShelfRow.kt` (new); `M/domain/operation/TransactionDraftValidator.kt`; strings. Test: `T/ui/operations/PaymentFormTest.kt`, `A/PaymentFormDeviceTest.kt`, `A/ui/operations/PaymentShelfRowTest.kt`.

**Consumes:** `PaymentSheet`, `SeveralAccountsOption`, `PaymentPlanner.plan`, `Payment.toDraft`/`toNewDraft`, `TransactionDraft.parts`, `BillProblems`.

**Produces:**

```kotlin
// TransactionEditUiState; selectedAccountId is the main account
val payment: SplitDraft? = null
val savedPaymentIds: Set<Long> = emptySet()
val paymentAccounts: List<PickableAccount>     // active money accounts and saved ones, without the main one and the people of the split
val resolvedPayment: ResolvedSplit?            // null with one account, without an amount, or when the kind isn't Expense
val paymentPlan: PaymentPlan?                  // null while either part of the bill has an excess or a missing amount

// TransactionEditViewModel
fun onPaymentChange(draft: PaymentDraft)

// TransactionDraftError
PAYMENT_TOO_MUCH, PAYMENT_AMOUNT_MISSING, DEBTS_DONT_FIT, MAIN_PAYS_NOTHING

@Composable
internal fun PaymentShelfRow(payment: ResolvedSplit, main: Account, accounts: List<PickableAccount>, plan: PaymentPlan?, onOpen: () -> Unit)
```

`TransactionFields` and the state's `prefilledFrom` get `payment`; `nextEntry` and a changed account from another tab clear it. `deleteBalanceChanges` adds up the entries of one account. The sheet starts with the selected account, or with the first money account when none or a debt is selected. The row's label and value are the existing `account_group_accounts` and `accounts_count`.

| String | EN | RU |
|---|---|---|
| `payment_debts_dont_fit` | The debts don't fit on the accounts in %1$s | Долги не помещаются на счета в %1$s |
| `payment_main_pays_nothing` | Nothing is taken from %1$s: untick it | С %1$s ничего не спишется: снимите отметку |

- [ ] **Step 1: Tests.** `PaymentFormTest`, built like `SplitFormTest`:
  - `theRentIsSavedAsTwoParts` and `withDenysOnTheMainAccount`: `TransactionDraft.parts` are those of `PaymentPlannerTest.rentWithADebt`.
  - `anotherAmountMovesTheParts`: 4000 → 4400 with ¼ gives 3300 / 1100; with an exact 1000 it gives 3400 / 1000, a stale warning, and saving is allowed.
  - `partsAboveTheAmountBlockSaving`; `debtsThatDontFitBlockSaving`; `noRateBlocksSaving`.
  - `accountsAndDebtsAreIndependent`: changing one leaves the other's draft as it was.
  - `someoneInTheSplitIsNotOfferedAsAnAccount`, and the reverse.
  - `theMainAccountInAnotherCurrency`: typed numbers stay, the bill is in the new currency, saving asks T12.
  - `incomeKeepsTheMainAccountAndExpenseBringsTheOthersBack`.
  - `aCopyLeavesArchivedAccountsOut`; `addAnotherKeepsOnlyTheMainAccount`; `closingWithAChangedPaymentAsks`.
  - `oneMinorUnitIsAnOrdinaryExpense`.

  `PaymentFormDeviceTest`: enter the rent through the UI, reopen it from the card's page, see 4000, delete it, and the dialog lists both accounts. `PaymentShelfRowTest`: "2 accounts", `Parents 3000 · My card 1000`, a warning and each error, at font scale 2.0 too.
- [ ] **Step 2:** See them fail. **Step 3:** Implement: `state.payment != null` draws `PaymentShelfRow` in place of `AccountShelfRow`, and the pill reads "2 accounts"; both open the sheet, not the picker.
- [ ] **Step 4:** UNIT `PaymentFormTest`, `SplitFormTest`, `EditorTabSwitchTest`, `NewDebtFormTest`; DEVICE `PaymentFormDeviceTest`, `PaymentShelfRowTest`, `SplitFormDeviceTest` pass.
- [ ] **Step 5:** Commit "Payments: entered and edited in the form".

### Task 10: The row in lists

**Files:** `M/designsystem/component/display/InlineMark.kt` (new), `M/designsystem/catalog/CatalogDisplay.kt`, `ComponentCatalog.kt`, `M/designsystem/icon/MaterialSymbols.kt`, `AppIcons.kt`; `M/ui/common/TransactionRow.kt`; strings; `docs/ui-design-system.md`. Test: `A/ui/common/PaymentRowTest.kt`, `A/ui/common/SplitRowTest.kt`.

**Consumes:** `TransactionItem.shownFor`, `Payment`, `SplitView.Shares.payers`.

**Produces:** `@Composable fun InlineMark(icon: ImageVector, description: String, modifier: Modifier = Modifier)`, used for the recurring mark too; `AppIcons.Linked` (Material Symbol `link`, copied as the header of `MaterialSymbols.kt` says).

The row is drawn from `item.shownFor(accountIds)`. With `showShares` every shown account is a `ShareLine` with a minus, before my share and the debts, when more than one is shown; elsewhere "Rent · Parents, My card". An account in another currency reads `25.00 € → −106.75 zł`, the bill's currency first. String `payment_mark`: "Paid from several accounts" / "Оплачено с нескольких счетов".

- [ ] **Step 1: Tests.** `allAccounts`: −4000.00, lines Parents −3000.00, My card −1000.00, My share 3000.00, Denys +1000.00 in this order. `onlyTheCard`: −1000.00, "Rent · My card", no lines, the mark. `onlyDenys`: +1000.00, "of 4000 zł · Parents, My card". `oneLineElsewhere`. `anOrdinaryExpenseHasNoMark`. `nothingIsCutAtFontScale2`, on 320x640.
- [ ] **Step 2:** See them fail. **Step 3:** Implement. **Step 4:** DEVICE `PaymentRowTest`, `SplitRowTest`; UNIT `DesignSystemBoundaryTest` pass.
- [ ] **Step 5:** Commit "Payments: the row".

### Task 11: Demo data, documents, last look

**Files:** `scripts/seed-db/generate-seed-db.mjs`, `docs/requirements.md` §5.2, `docs/ui-design-system.md`, `README.md`, the spec if something changed.

- [ ] **Step 1:** Demo database: the rent from two accounts, one with a debt, one that overflows onto the second account, one with an account in another currency; list them in the script's header. `node scripts/seed-db/generate-seed-db.mjs` reports no violation, and the file imports in the app.
- [ ] **Step 2:** `docs/requirements.md` §5.2, after the paragraph about sharing: "An expense may be paid from several accounts. Each account keeps an expense of its own part; the application enters, shows, edits and counts them as one."
- [ ] **Step 3:** Run all of `testDebugUnitTest`, `lintDebug`, and the instrumented tests on 320x640 at 160 dpi, as CI does.
- [ ] **Step 4:** By hand on the demo database: every line of the spec's "Done when", in both themes, at font scale 1.0 and 2.0, in Russian and English.
- [ ] **Step 5:** A fresh review of the whole branch against the spec; fix what it finds; commit "Payments: demo data and documents".
