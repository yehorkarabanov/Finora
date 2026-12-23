# Split Expense Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One expense can be shared with people: the paying account loses the full amount, each person's debt grows by their share, and only the owner's share counts as spending.

**Architecture:** A split expense stays one `operation`. Its ledger has one negative entry (the paying account) and one positive entry per person. Two new tables remember what the ledger cannot: `expense_split` (my share, in the expense's currency) and `expense_share` (each share in the expense's currency, how it was set, the rate used). `SplitCalculator`, a pure function, turns rules and a total into amounts everywhere: sheet, form, save. Totals read `my_share_minor` instead of the entry amount. The sheet lives in `ui/split` and knows nothing about the expense form, so shared events (#114) can reuse it.

**Tech Stack:** Kotlin 2.5.0, Jetpack Compose (material3 1.5.0), Room, Hilt, JUnit 4, mockk, Compose UI test.

**Spec:** `docs/superpowers/specs/2026-12-23-split-expense-design.md`, plus "A share in another currency" of `docs/superpowers/specs/2026-12-23-debts-design.md`.

## Global Constraints

- **Do not start Task 1 before the debts PR exists** (its thread writes here). Task 0 first. Until then no Gradle and no emulator.
- Database version 8. Never `fallbackToDestructiveMigration`. Migrations 1 to 7 stay as they are.
- No new dependencies. Kotlin stays 2.5.0. minSdk is 33.
- An expense without shares is stored, read, listed and summed exactly as today.
- "The shares always add up to the total": my share + the others = the full amount, in the expense's currency, to the minor unit.
- "What the owner typed never changes by itself." A ⚠ never blocks saving.
- A rate never changes a saved amount.
- Reuse `AmountEntryPad`, `AmountCaret`, `AmountCalculatorState`, `EditorAmount` and the search-and-add field from debts. No second keypad, no second search field.
- UI follows `docs/ui-design-system.md` (read it before Task 7); `DesignSystemBoundaryTest` stays green. A new or changed shared component gets its catalog entry in the same task.
- Every string goes into `values/strings.xml` and `values-ru/strings.xml` (four plural forms in Russian, the app's formal "вы").
- `combine` takes five typed flows and the form view models are full: nest new flows.
- Execution: in this thread, task by task, one Gradle run at a time (the machine is short of memory). A fresh reviewer reads the diff after Task 5 (data and sums) and after Task 13.
- Commit after every task, by path, no `Co-Authored-By`. Push only at the end (Task 13). No merge, no issue comments, no closing keywords.
- Python only as `uv run --no-project python`.

**Paths.** `M` = `app/src/main/java/com/yehor/finora`, `T` = `app/src/test/java/com/yehor/finora`, `A` = `app/src/androidTest/java/com/yehor/finora`.

**Commands** (Git Bash, repo root):

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
./gradlew :app:testDebugUnitTest                                  # UNIT
./gradlew :app:testDebugUnitTest --tests '*ClassName'             # UNIT <Class>
"$ANDROID_HOME/emulator/emulator" -avd Medium_Phone_API_37.0 -read-only -no-window -port 5594
ANDROID_SERIAL=emulator-5594 ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.yehor.finora.<Class>   # DEVICE <Class>
```

Every task: write the test, see it fail (a compile error counts), implement, run UNIT, commit.

## What the spec leaves open, decided here

| Question | Decision |
|---|---|
| Rounding leftover when my own share was set | It goes to me, also when I'm on ½ or 25%. If I typed an exact amount, it goes to the first person whose share wasn't typed: a typed amount never moves. |
| Nobody is on "Equal", something is left, "Me" has a share that was set | "Me" becomes "Equal" and takes the rest: whatever is assigned to nobody is mine. |
| Percentages | Up to 2 decimals. |
| "Done" while the keypad is open | Closes the keypad and shows the list again, as in the interactive mockup; "Done" on the list applies the split. Back works the same way: calculator, keypad, sheet. |
| The first digit after opening a share | Replaces the number; backspace and a placed caret edit it. |
| Rounding a converted amount | Half up, as `RateConverter`. A share that converts to 0 has to be typed. |
| No direct rate for the pair | Typed by hand. No inverse rate and no third currency, as elsewhere in the app. |
| Duplicating a converted share | Rule and typed amounts are copied; a converted amount uses today's saved rate, since the copy is a new expense. |
| A debt is deleted | Only its amount moves to me. Other people keep theirs: on the next edit, shares whose rule no longer gives the saved amount are treated as typed. |
| "Paid for others" in the Transactions summary | The other people's part of every expense shown in full. Shares shown without the paying account are a second line, "Paid for Denys" (one debt chosen) or "Paid for chosen debts". Per currency, not converted. |
| "An expense where my share is 0 is not counted" | Not in spending and its counts. The Transactions summary still counts it as one of the listed transactions. |
| Shares of several chosen debts in different currencies | Their sum is shown in the expense's currency. |
| A share line of another currency | `20.00 € → +85.40 zł`, so the lines still add up. |
| CSV | `my_share` is filled for every expense (the full amount when not split), so the column adds up to spending. Share rows have type `SHARE`, an empty `id` and the expense's id in `split_of`. |
| "Amount 210 zł (was 180)" in the spec's sketch | A note for the reader; the mockup shows only 210. Nothing is added to the amount. |

## Review Focus

1. **Editing only the note of a saved split.** Balances stay to the cent, also after another debt was deleted, rates changed, a person was archived or stopped being a debt. (Tasks 1, 3, 10)
2. **Tiny totals and other scales:** 0.01 for three people, JPY without decimals. People with 0 are not recorded, and a new person with 0 doesn't get a debt. (Tasks 1, 10)
3. **The paying account changes to another currency and back,** with typed shares, a debt in the new currency, and a pair without a rate. (Tasks 1, 10)
4. **A person of the split becomes the paying account** (possible when a debt changed its type). They leave the split while they pay; nobody owes themselves. (Task 10)
5. **An interrupted share:** division by zero in the calculator, emptied text, unticking the person being edited, rotation with the keypad open. The sheet never applies a half-typed or stale amount. (Tasks 8, 9)

## File Structure

| File | Responsibility |
|---|---|
| `M/domain/split/ShareRule.kt` (new) | how a share was set, and its stored form |
| `M/domain/split/SplitDraft.kt` (new) | an editable split: people, rules, typed amounts |
| `M/domain/split/SplitCalculator.kt` (new) | rules + total + rates → amounts, warnings, excess |
| `M/domain/split/ExpenseSplit.kt` (new) | a saved split as read, `SplitWrite` as written, conversions to a draft |
| `M/data/db/SplitSql.kt` (new) | the SQL fragments for my share and for the visible amount |
| `M/domain/operation/SplitView.kt` (new) | what a list shows of a split under an account filter |
| `M/domain/account/AccountDeletion.kt` (new) | what deleting an account changes |
| `M/designsystem/component/input/AmountPill.kt`, `display/WarningLine.kt` (new) | tappable amount; ⚠ with a line of text |
| `M/ui/split/SplitSheetState.kt` (new) | state of the sheet, testable without Compose UI |
| `M/ui/split/SplitSheet.kt`, `ShareKeypad.kt` (new) | the sheet; its keypad half |
| `M/ui/operations/SplitShelfRow.kt` (new) | the form's row |

The numbers used by the tests, from the spec ("December"): opening 3000 on `Main card`; Restaurant 180 (me, Denys, Anna 60 each); Taxi 50 (me, Denys 25 each); Coffee 15; `Denys → Main card` 50. Spent 100, paid for others 145, Main card 2805, Denys 35, Anna 60. `A/SplitFixture.kt` (Task 3) creates them.

---

### Task 0: Move onto the finished debts branch

- [x] Rebased onto `feat/debts-dev` at 3decca2 (PR #116). `VERSION` is 7. What the debts code means for this plan:
  - `AccountSearchColumn` draws groups and can't put "Me" and the ticked people first or hide its field while the keypad is open. The sheet therefore composes `SearchField`, `AccountPickerModel` and `AddPersonRow` (made `internal`) itself; nothing is copied.
  - `NameMatcher.search(query)` returns the test for a name; `AccountPickerModel.matches` wraps it.
  - `onNewDebt`, `onAccountChange` and `prefilled` keep only the one person who is the account. They must also keep the people of the split. A person only in the split doesn't travel to the Transfer tab.
  - `EditorController.hasUnsavedChanges` on the Transfer tab counts `state.newDebts`, so people of a split are covered.
  - `isLargeText()`: from font scale 1.5 on, amounts move under the name.
  - `shortAmount(minor, currency, signed)` is in `ui/accounts/AccountsListLogic.kt`.
  - A debt's figures on its page and in its statistics are already neutral.

### Task 1: The rule of a split

**Files:** create `ShareRule.kt`, `SplitDraft.kt`, `SplitCalculator.kt`; tests `T/domain/split/SplitCalculatorTest.kt`, `ShareRuleTest.kt`.

**Produces:**

```kotlin
sealed interface ShareRule {
    data object Equal : ShareRule
    data class Fraction(val parts: Int) : ShareRule                       // 2, 3 or 4
    data class Percent(val value: BigDecimal) : ShareRule
    /** Typed in major units for a bill of [total]. */
    data class Exact(val amount: BigDecimal, val total: Money) : ShareRule
}
fun ShareRule.store(): String                                             // EQUAL, 1/2, 1/3, 1/4, 12.5%, EXACT
fun shareRuleOf(stored: String, share: Money, total: Money): ShareRule    // unknown text: Exact

data class SplitPerson(val accountId: Long, val rule: ShareRule = ShareRule.Equal, val recorded: Recorded? = null)
/** The debt's amount when its currency differs; null means "at the latest rate". */
sealed interface Recorded {
    data class AtRate(val from: Currency, val rate: BigDecimal, val date: LocalDate) : Recorded
    data class Typed(val money: Money, val share: Money, val rate: AtRate? = null) : Recorded     // rate: what "At the rate" returns to
}
data class SplitDraft(val me: ShareRule?, val people: List<SplitPerson>)  // me == null: not ticked; people in list order

data class ResolvedShare(val accountId: Long, val rule: ShareRule, val share: Money, val recorded: Money?, val rate: Recorded.AtRate?,
    val shareStale: Boolean, val recordedStale: Boolean)                  // recorded == null: has to be typed
data class ResolvedSplit(val total: Money, val myRule: ShareRule?, val mine: Money, val mineStale: Boolean, val people: List<ResolvedShare>, val excess: Money?) {
    val sharing: List<ResolvedShare>                                      // share > 0: what gets recorded
    val missingAmount: ResolvedShare?                                     // first of `sharing` without a recorded amount
}
object SplitCalculator { fun resolve(draft: SplitDraft, total: Money, currencyOf: (Long) -> Currency, rates: RateTable): ResolvedSplit }
```

All `BigDecimal`s are kept with `stripTrailingZeros()`, so 80 and 80.00 are equal.

- [ ] **Step 1: `SplitCalculatorTest`.**
  - `specTable`, for 180 PLN (me / Denys / Anna): all equal 60/60/60; Denys ½ 45/90/45; Denys 80 50/80/50; Denys 80 + Anna 25% 55/80/45; Denys 80 + Anna 40 60/80/40; Denys 85.50 47.25/85.50/47.25.
  - `leftoverIsMine`: 100/3 → 33.34/33.33/33.33. `leftoverWithoutMe`: me off, three equal, and me off, three at ⅓: 33.34/33.33/33.33, `myRule == null`, mine 0.
  - `leftoverSkipsTypedAmounts`: 100.01, me typed 40, two equal → 40.00/30.01/30.00. Me ½ with three equal of 100 → 50.02 and 16.66 each.
  - `restNobodyTookIsMine`: Denys 80, Anna 40, me off → me 60 and `myRule == Equal`; me ¼ and Denys 80 → me 100, `Equal`. `noPeople`: me off → all mine.
  - `excess`: Denys 80 + Anna 120 → excess 20.00, equal shares 0; Denys 180, others equal → 0 each, no excess, `sharing` is only Denys.
  - `newTotal`: Denys typed 80 for 180, now 210 → 65/80/65, Denys `shareStale`; back at 180 → not stale. ½ and 25% follow the total and are never stale.
  - `tinyTotals`: 0.01 for three → mine 0.01, `sharing` empty; 100 JPY for three → 34/33/33; `Exact(80.50)` typed for PLN on a JPY bill → 80, stale.
  - `hugeTotal`: 999 999 999 999.99 at 33.33% doesn't overflow.
  - `sumsAlwaysMatch`: 2000 random drafts (fixed seed; 0 to 5 people, every rule, totals 1 to 10^9): without `excess`, mine + shares == total, and nothing is negative.
  - Conversion, EUR bill of 60, Denys in PLN, table 4.27 of 2026-12-23: share 20.00 → recorded 85.40 with that rate and date. A saved `AtRate(EUR, 4.27)` and a table of 4.50: share 25 → 106.75. `Typed(86 PLN, share 20 €)` stays 86 with share 25, `recordedStale`. Same currency: recorded == share, rate null, a `Typed` value ignored. No rate, or a result of 0 or out of range: recorded null, `missingAmount` is Denys. `AtRate(from = EUR)` with a bill now in USD: the table's USD→PLN rate.
- [ ] **Step 2: `ShareRuleTest`:** `store()` and back for every rule, including 12.5%; `shareRuleOf("???")`, `("1/7")`, `("-5%")`, `("abc%")` are `Exact(share, total)`.
- [ ] **Step 3: implement.** Order of work: round every set share down (fraction, percentage) or take the typed amount; `rest = total − set`. `rest < 0`: excess. People on Equal: `rest / count` each, the remainder goes to the receiver. Nobody on Equal: if the exact, unrounded shares add up to less than the total, `me = Equal` and takes `total − others`; otherwise `rest` is rounding and goes to the receiver. Receiver: me if ticked and not typed, else the first person not typed. Use `BigDecimal` for the products; `total × percent` overflows a Long.
- [ ] **Step 4:** UNIT, commit "Split expense: how shares are worked out".

### Task 2: Database version 8

**Files:** modify `M/data/db/Entities.kt`, `FinoraDatabase.kt`, `Daos.kt`, `InvariantChecker.kt`, `M/domain/dataio/DataIoModels.kt` (`KnownSchemas` 8); generated `app/schemas/com.yehor.finora.data.db.FinoraDatabase/8.json`; tests `A/MigrationV8Test.kt`, `A/SplitInvariantTest.kt` (new), `T/domain/dataio/KnownSchemasTest.kt` (as is).

**Produces:**

```kotlin
@Entity(tableName = "expense_split")   // FK operation, CASCADE
data class ExpenseSplitEntity(@PrimaryKey operation_id: Long, my_share_minor: Long, my_rule: String?)
@Entity(tableName = "expense_share", primaryKeys = [operation_id, account_id], indices = [account_id])   // FK expense_split CASCADE, FK account
data class ExpenseShareEntity(operation_id: Long, account_id: Long, share_minor: Long, rule: String, rate: String?, rate_date: String?, position: Int)
interface SplitDao { suspend fun insertSplit(e: ExpenseSplitEntity); suspend fun insertShares(l: List<ExpenseShareEntity>); suspend fun deleteSplit(operationId: Long); suspend fun sharesOf(operationId: Long): List<ExpenseShareEntity> }
```

`my_rule` null means "Me" is not ticked. `rate` is a canonical decimal string like `exchange_rate.rate`, set only for a converted amount.

- [ ] **Step 1: `MigrationV8Test`:** from 7 with accounts, an expense, a transfer and tags: every row unchanged, both tables exist and are empty; the full chain 1 → 8 validates.
- [ ] **Step 2: `SplitInvariantTest`** (in-memory database): the December data pass; one broken copy per check below is reported under that name; a split whose Denys is now `BANK` or whose payer is `DEBT` passes.

| Check | Violated when |
|---|---|
| `expense entry not negative` (rewritten) | an EXPENSE hasn't exactly one negative entry, has a zero entry, or has more entries than one without an `expense_split` |
| `split on other operation` | `expense_split` on a type other than EXPENSE |
| `split without shares` | `expense_split` with no `expense_share` |
| `split share not positive` | `share_minor <= 0`, or `my_share_minor < 0` |
| `split shares differ from total` | my share + shares ≠ −(paying entry) |
| `split share and ledger differ` | a share without exactly one positive entry on its account, a positive entry without a share, or, in the bill's currency, an entry ≠ `share_minor` |
| `split share on paying account` | a share's account is the paying one |
| `split rate invalid` | `rate` fails the `exchange_rate` patterns, or only one of `rate`, `rate_date` is set |
| `split storage class` | `my_share_minor` or `share_minor` isn't an integer |

- [ ] **Step 3: implement.** `VERSION = 8`, `AutoMigration(from = 7, to = 8)` (two new tables need no hand-written SQL). Build once to export `8.json`, copy its `identityHash` into `KnownSchemas`.
- [ ] **Step 4:** UNIT, DEVICE `MigrationV8Test`, `SplitInvariantTest`; commit "Database 8: shares of an expense".

### Task 3: Saving, reading, changing and deleting a split

**Files:** create `ExpenseSplit.kt`, `A/SplitFixture.kt`, `A/SplitExpenseRepositoryTest.kt`, `T/domain/split/ExpenseSplitTest.kt`; modify `OperationRepository.kt`, `TransactionRepository.kt`, `OperationWithDetails.kt`, `Daos.kt` (`observedEntities`, `latestAccountId`, `amountsOf`), `TransactionDraft.kt`, `TransactionItem.kt`; test `A/RecurringRepositoryTest.kt`.

**Produces:**

```kotlin
data class SplitWrite(val myShareMinor: Long, val myRule: ShareRule?, val shares: List<ShareWrite>)
data class ShareWrite(val accountId: Long, val shareMinor: Long, val recordedMinor: Long, val rule: ShareRule, val rate: Recorded.AtRate?)
fun ResolvedSplit.toWrite(): SplitWrite?                       // null when nobody else has a share
data class ExpenseShare(val account: Account, val share: Money, val recorded: Money, val rule: ShareRule, val rate: Recorded.AtRate?)
data class ExpenseSplit(val mine: Money, val myRule: ShareRule?, val shares: List<ExpenseShare>)
fun ExpenseSplit.toDraft(): SplitDraft                         // for editing
fun ExpenseSplit.toNewDraft(): SplitDraft?                     // for duplicating
// TransactionDraft gains   split: SplitWrite? = null
// TransactionItem gains    split: ExpenseSplit? = null
val TransactionItem.payer: TransactionEntryView                // the negative entry of an expense, otherwise the first one
// insertOperation, updateOperation gain   split: SplitWrite? = null
```

- [ ] **Step 1: `ExpenseSplitTest`.**
  - `toDraft` then `resolve` gives the saved amounts for every row of the spec table and for a converted share.
  - `staleRulesBecomeTyped`: saved 120/60 with both "Equal" (Denys was deleted) → me Equal, Anna `Exact(60)`; the resolve gives 120/60 with no ⚠. A saved entry that isn't share × rate → `Typed`.
  - `toNewDraft`: archived people and accounts that aren't debts are left out, nobody left → null; `AtRate` becomes null; typed amounts stay.
- [ ] **Step 2: `SplitExpenseRepositoryTest`** on the December data:
  - `restaurant`: Main card −180, Denys +60, Anna +60; the read item has mine 60, shares in saved order, `payer` = Main card.
  - `decemberBalances`: 2805, 35, 60.
  - `editTotal`: 210 with Denys typed 80 → −210, 80, 65, mine 65. `removePerson`, `addPerson`, `removeSplit` (one entry left, no rows in the two tables), `splitAnOrdinaryExpense`.
  - `changePayer` keeps the shares; to an account in EUR without confirmation throws `CurrencyChangeNotConfirmedException` and changes nothing.
  - `delete` returns every account to its old balance; `deleteAfterRepayment` leaves Denys at −50.
  - `noteOnly`: a split with `AtRate` 4.27, the table now 4.50, Denys archived and Anna turned into `BANK`: save with only a new note → every entry has the same amount.
  - `openingDate`: a debt whose opening balance is later than the expense throws `OpeningBalanceOrderException`; with `moveOpeningBalanceBack` it is moved.
  - `rejected`, nothing written: a share on the payer, one account twice, a share of 0, sums that differ from the total, a split on an income, a new share on an account that isn't a debt, a split paid from a debt, a new share on an archived account.
  - `overflow`: a share that overflows a debt's balance throws `MoneyOverflowException`, nothing written.
  - `defaults`: `latestAccountId` is the payer even when a share sits on an account that is no longer a debt.
  - `RecurringRepositoryTest`: a generated expense that was split later still shows −180 in the schedule's history.
- [ ] **Step 3: implement.** Entries to write = payer + one per share, and every existing check (archived, opening date, overflow) runs over all of them. `updateOperation` updates the paying entry by id (`updateEntry` by operation goes away), then deletes and re-inserts the share entries and both split rows; net change per account is checked with the deltas of `updateTransfer`, moved into a shared function. Accounts already in this operation may stay archived or be of another type. `OperationWithDetails` gets the two relations.
- [ ] **Step 4:** UNIT, DEVICE `SplitExpenseRepositoryTest`, `OperationRepositoryEditTest`, `TransactionRepositoryTest`, `RecurringRepositoryTest`; commit "Split expense: save, edit and delete".

### Task 4: Deleting an account that has shares

**Files:** create `AccountDeletion.kt`, `A/SplitAccountDeletionTest.kt`; modify `AccountRepository.kt`, `Daos.kt`.

**Produces:**

```kotlin
data class AccountDeletion(
    val keptExpenses: Int, val sharesToMe: List<Money>,                  // per currency of the expenses
    val deletedTransfers: Int, val deletedOther: Int,                    // incomes and expenses of the account itself
    val deletedSplits: Int,                                              // of deletedOther: with shares of other people
    val balanceChanges: List<Pair<Account, Money>>)                      // other accounts, zero changes left out
suspend fun AccountRepository.deletionOf(id: Long): AccountDeletion
```

- [ ] **Step 1: device tests.**
  - `deleteDenys`: before: 2 kept, 85.00 PLN to me, 1 transfer, Main card −50.00. After: Restaurant mine 120, Anna still 60; Taxi is an ordinary expense of 50; Main card 2755; spending 185; `InvariantChecker` is clean.
  - `deletePayer`: 1 transfer, 3 other, of them 2 splits, Denys −85 + 50 = −35.00, Anna −60.00. After: Denys 0, Anna 0.
  - `shareInAnotherCurrency`: 20 € recorded as 85.40 zł → "20.00 €" to me.
  - `editAfterDeletion`: changing only Restaurant's note keeps 120 and 60.
- [ ] **Step 2: implement** in `delete`'s transaction: add each deleted `share_minor` to `my_share_minor` and touch `updated_at`; delete the account's entries and shares of split expenses; delete splits left without shares; then today's `deleteAllTouchingAccount`.
- [ ] **Step 3:** UNIT, DEVICE `SplitAccountDeletionTest`, `AccountRepositoryTest`; commit "Deleting a debt keeps the shared expenses".

### Task 5: Every total uses my share

**Files:** create `SplitSql.kt`, `A/SplitTotalsTest.kt`; modify `AnalyticsQuery.kt`, `AnalyticsRows.kt`, `TransactionQuery.kt`, `AnalyticsRepository.kt`, `Daos.kt` (`directTotals`), `OperationWithDetails.kt` (`SummaryRow`), `TransactionRepository.kt`, `TransactionItem.kt` (`CurrencySummary`), `Buckets.kt` (`AccountFigures`); tests `T/data/db/AnalyticsQueryTest.kt`, `TransactionQueryTest.kt`, `T/domain/analytics/BucketPlanTest.kt`, `A/AnalyticsPlanTest.kt`, `A/perf/IndexAuditTest.kt` (its copied texts).

**Produces:**

```kotlin
// CurrencySummary gains  paidForOthers: Money, paidForDebts: Money               (both positive, zero by default)
// AccountFigures gains   paidForOthers: Money, paidForOthersCount: Int, paidForAccount: Money, paidForAccountCount: Int
//                        reconciles(): start + income − expense − paidForOthers + paidForAccount + in − out + initial == end
```

- [ ] **Step 1: `SplitTotalsTest`** on the December data:
  - `spending` by category, by tag, by account and per day: Restaurants 75, Transport 25; all on Main card; none on Denys or Anna. Counts: 3 expenses.
  - `paidEntirelyForOthers`: an expense with my share 0 adds nothing to sums or counts, but the list contains it.
  - `mainCardFigures`: 3000, −100, −145 (2), +50 = 2805; `denysFigures`: 0, +85 (2), −50 = 35; both `reconciles()`.
  - `overview`: Main card expense 100, net −195; Denys expense 0, income 0, net +35.
  - `summary`: no accounts chosen: expense 100, for others 145, income 0; Main card: the same; Denys: expense 0, `paidForDebts` 85; Denys + Anna: 145. Main card + Denys: expense 100, for others 145, `paidForDebts` 0. Two debts in different currencies: the operation is counted once.
  - `amountFilter`: 150..200 without accounts or with Main card finds Restaurant; 55..65 with Denys finds it, 150..200 with Denys doesn't; with Denys + Anna 110..130 finds it.
  - `amountSort`: Denys chosen: Restaurant (60), transfer (50), Taxi (25); without accounts: Restaurant 180, then 50s; also with `sortFactors` and a EUR debt.
  - `categoryFilter`: Restaurants + Denys finds Restaurant with its shares, Transport + Anna finds nothing.
  - `directTotals` returns −100 for the period.
- [ ] **Step 2: `AnalyticsPlanTest`:** `expense_split` is reached by its primary key in every aggregate, never scanned. Its hand-copied SQL follows the new queries.
- [ ] **Step 3: implement.** For `Measure.EXPENSE`: `LEFT JOIN expense_split s ON s.operation_id = o.id`, `e.amount_minor < 0`, `(s.operation_id IS NULL OR s.my_share_minor > 0)`, sum `COALESCE(s.my_share_minor, ABS(e.amount_minor))`. Income and transfer queries keep their text. `buildSummary` now counts only entries the filter shows: income entries, paying entries, and shares only where the paying account isn't chosen. The amount filter and both amount sorts use one `SplitSql` definition of the visible amount: the paying entry when no account or the paying one is chosen, otherwise the sum of the chosen shares; transfers and incomes keep today's behavior.
- [ ] **Step 4:** UNIT, DEVICE `SplitTotalsTest`, `AnalyticsRepositoryTest`, `AnalyticsPlanTest`, `MultiCurrencyAmountSortTest`, `CategoryRepositoryTest`; commit "Totals count only my share".

### Task 6: CSV and backups

**Files:** modify `CsvFormat.kt`, `CsvExporter.kt`; tests `A/SplitExportTest.kt`, `A/SplitBackupTest.kt` (new), the CSV assertions of `A/TransactionRepositoryTest.kt` and any `CsvFormat` unit test.

- [ ] **Step 1: `SplitExportTest`:** header ends with `…,updated_at_utc,my_share,split_of`. Restaurant gives three rows: `EXPENSE` −180.00 with `my_share` −60.00; `SHARE` rows with an empty id, `split_of` = the expense's id, account Denys / Anna, +60.00 PLN, the expense's date, category, tags and description, and an empty `my_share`. Coffee has `my_share` −15.00; a transfer and an income have none. Filtered by Denys: the whole expense with all its rows. `result.count` counts transactions, not rows.
- [ ] **Step 2: `SplitBackupTest`:** export the December data plus a converted share, `BackupImporter.stage` it: `Ready`, and the staged file holds the same `expense_split` and `expense_share` rows. A version 7 file (made with `MigrationTestHelper`) stages as `Ready(upgradedFrom = 7)` with both tables empty. A file with broken shares is `INVARIANT_VIOLATIONS`.
- [ ] **Step 3:** implement, UNIT, DEVICE both classes and `DebtBackupTest`; commit "Export and backup of shared expenses".

### Task 7: Lists and statistics

**Files:** create `SplitView.kt`, `T/domain/operation/SplitViewTest.kt`, `A/ui/common/SplitRowTest.kt`; modify `TransactionRow.kt`, `TransactionsList.kt`, `TransactionsScreen.kt`, `DashboardScreen.kt`, `AccountDetailScreen.kt`, `AccountAnalyticsScreen.kt`, `StatisticsTags.kt`, `AccountFlows.kt`; tests `TransactionsSectionsTest.kt`, `AccountFlowsTest.kt`.

**Produces:**

```kotlin
sealed interface SplitView {
    data class Whole(val paid: Money, val mine: Money, val shares: List<ExpenseShare>) : SplitView
    data class Shares(val shares: List<ExpenseShare>, val sum: Money, val paid: Money, val payer: Account) : SplitView
}
fun splitView(item: TransactionItem, accountIds: Set<Long>): SplitView?          // null: not a split expense
fun dayAmount(item: TransactionItem, accountIds: Set<Long>): Money?              // null: adds nothing to a day's total
@Composable fun TransactionRow(item, onClick, modifier, accountIds: Set<Long> = emptySet(), showShares: Boolean = false)
internal fun dayNet(items: List<TransactionItem>, accountIds: Set<Long> = emptySet()): Money?
enum class AccountFlow { START, INITIAL, INCOME, PAID_FOR_ACCOUNT, TRANSFERS_IN, EXPENSES, PAID_FOR_OTHERS, TRANSFERS_OUT }
```

- [ ] **Step 1: unit tests.**
  - `splitView`: no accounts or Main card (with or without Denys) → `Whole`; Denys → `Shares`, sum 60; Denys + Anna → sum 120; Denys (PLN) + Max (JPY) on a EUR bill → sum in EUR; an ordinary expense and a transfer → null.
  - `dayNet`: Restaurant + Coffee → −75; with a share in EUR still −75; only Denys' shares → null; filtered by Denys, his share and an expense of 20 from his account → −20; Restaurant + Coffee + an income of 10 → −65.
  - `accountFlowRows`: Main card START 3000, EXPENSES −100, PAID_FOR_OTHERS −145 after it, TRANSFERS_IN +50; Denys START 0, PAID_FOR_ACCOUNT +85, TRANSFERS_OUT −50; zero rows left out.
- [ ] **Step 2: `SplitRowTest`:** in the list: "−180.00 zł" and the lines "My share 60.00 zł", "Denys +60.00 zł", "Anna +60.00 zł", one tap target that opens the expense; elsewhere the subtitle "My share 60 · Denys, Anna" and no lines; filtered by Denys: "+60.00 zł" in `onSurface` (not `income`), subtitle "of 180 zł · Main card"; Denys + Anna: "+120.00 zł" with two lines; a converted share reads "20.00 € → +85.40 zł"; the summary card shows "Paid for others" and hides it at zero; five people at font scale 2.0 on 320dp: no amount is cut.
- [ ] **Step 3: implement.** Lines: start inset of the text column with a 2dp `hairline` bar, `bodySmall` `onSurfaceVariant` names, `AmountSmallStyle` amounts in `onSurface`. The Transactions list passes `showShares = true` and the filter's accounts; Home, the account's page and both statistics pass only the accounts. `SummaryCard`: one line per non-zero "Paid for…" under a currency's figures. Account statistics: neutral amount, `AppIcons.People` (new, `group` from Material Symbols) on a neutral circle, subtitle "2 expenses", a tap opens the account's expenses of the period; "Paid for %1$s" takes the account's name.
- [ ] **Step 4: strings.** `split_my_share` (My share / Моя доля), `split_line` (My share %1$s · %2$s / Моя доля %1$s · %2$s), `split_of_total` (of %1$s · %2$s / из %1$s · %2$s), `paid_for_others` (Paid for others / Оплачено за других), `paid_for_account` (Paid for %1$s / Оплачено за %1$s), `paid_for_debts` (Paid for chosen debts / Оплачено за выбранных), plural `expenses_count` (%1$d expense, expenses / %1$d расход, расхода, расходов, расхода).
- [ ] **Step 5:** previews of the row in all four forms (light, dark), UNIT, DEVICE `ui.common.SplitRowTest`, `ui.LargeFontScreensTest`; commit "Shares in lists and statistics".

### Task 8: State of the split sheet and its small parts

**Files:** create `SplitSheetState.kt`, `AmountPill.kt`, `WarningLine.kt`, `T/ui/split/SplitSheetStateTest.kt`; modify `AmountEntryPad.kt`, `ComponentCatalog.kt` / `CatalogLists.kt`; test `A/ui/operations/AmountBlockTest.kt` (or its neighbor for the pad).

**Produces:**

```kotlin
enum class ShareUnit { MONEY, PERCENT }
enum class ShareTarget { SHARE, RECORDED }
/** The open keypad. accountId null = me. fresh = the first digit replaces the number. */
data class ShareEdit(val accountId: Long?, val target: ShareTarget, val unit: ShareUnit, val text: String, val fresh: Boolean)

@Stable class SplitSheetState(val total: Money, initial: SplitDraft?, accounts: List<Account>) {   // accounts: who can be ticked, in usage order
    val rows: List<Account>                    // ticked at opening first, then the others; new people after the ticked ones
    val edit: ShareEdit?
    fun isTicked(id: Long?): Boolean
    fun resolve(rates: RateTable): ResolvedSplit
    fun toggle(id: Long?)                      // a new tick starts on Equal
    val newDebts: List<NewDebt>
    fun add(person: NewDebt); fun tickFound(id: Long)          // both ticked, placed after the ticked ones
    fun open(id: Long?, rates: RateTable); fun close()
    fun setRule(rule: ShareRule); fun setUnit(unit: ShareUnit); fun setTarget(target: ShareTarget); fun useRate()
    fun onText(text: String)
    fun result(rates: RateTable): SplitDraft?  // null: nobody else is ticked
    companion object { fun saver(…): Saver<SplitSheetState, Any> }
}
@Composable fun AmountPill(amount: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, onClickLabel: String? = null)
@Composable fun WarningLine(text: String, modifier: Modifier = Modifier)
// AmountEntryPad gains   fresh: Boolean = false, quickRow: (@Composable () -> Unit)? = null   (null: today's quick amounts)
```

- [ ] **Step 1: `SplitSheetStateTest`:**
  - `opensWithMeTicked`: nobody else; `result == null`. Ticking Denys and Anna gives 60/60/60. Unticking both gives null again.
  - `restBecomesMine`: Denys 80, Anna 40, me off → me is ticked with 60, and `result.me == Equal`.
  - `caret`: open Denys at 86.50, an edited text "85.5" gives `Exact(85.5)`; `firstDigitReplaces`: `fresh` is true after `open` and false after typing.
  - `emptyTextIsEqual`; `percent`: "25" → 45.00, label rule `Percent(25)`; switching the unit alone changes no rule and shows 60 of 180 as "33.33".
  - `fractionsKeepTheKeypadOpen`; `openAnotherPerson` switches the edit; `untickTheEditedPerson` closes it.
  - `recorded`: open Denys (PLN) on a EUR bill, target RECORDED, "86" → `Typed(86 PLN, share 20 €)`; `useRate` returns to the saved rate, or to the latest one.
  - `resultOfUntouchedDraftIsEqual`: opening a saved split and "Done" gives an equal draft, so the form isn't "changed".
  - `newPersonGoesAfterTheTicked`, ticked; `payerIsNotOffered` is the caller's job and isn't tested here.
  - `survivesSaving` through the saver with the keypad open, a typed share and a new person.
- [ ] **Step 2: pad test:** with `fresh` a digit replaces "60.00" by "8", backspace makes "60.0", a placed caret inserts; `quickRow` replaces the quick amounts; the editor's own pad is unchanged.
- [ ] **Step 3: implement.** `AmountPill`: 36dp pill in a 48dp target, `AmountSmallStyle`; selected = `primary` ring and soft fill. `WarningLine`: 14dp `AppIcons.Warning` and `bodySmall`, both `tertiary`, wraps to more lines. Both in the catalog.
- [ ] **Step 4:** UNIT, DEVICE the pad test, commit "Split sheet: state, share amounts and the keypad's parts".

### Task 9: The split sheet

**Files:** create `SplitSheet.kt`, `ShareKeypad.kt`, `A/ui/split/SplitSheetTest.kt`; modify `AccountPicker.kt` (`AddPersonRow` becomes `internal`).

**Produces:**

```kotlin
/** Knows nothing about the expense form. onDone gets null when nobody else is ticked, and the people created here. */
@Composable fun SplitSheet(total: Money, initial: SplitDraft?, people: List<PickableAccount>, data: AccountPickerData, rates: RateTable,
    onDone: (SplitDraft?, List<NewDebt>) -> Unit, onDismiss: () -> Unit)
```

- [ ] **Step 1: `SplitSheetTest`:**
  - `list`: title "Split 180 zł"; "Me" first and ticked, then saved people, then the rest with settled ones; ticking Denys and Anna shows three times "60.00 zł", "equally" and "My share 60.00 zł".
  - `search`: "Денис" leaves Denys and `Add “Денис”`; the Add row creates a ticked person in the bill's currency; a found person is ticked and the search is cleared.
  - `keypad`: a tap on Denys' amount hides the search field and "My share" and shows "Denys's share"; ½ → 90.00, others 45.00; typing 8, 0 → 50/80/50, "exact amount" in `primary`; Equal returns. `%` and 25 → 45.00. The calculator: `35+12+8` → 55.
  - `caretOnDevice`: 86.5 typed, a tap between 6 and the separator, backspace, 5 → "85.5".
  - `done`: closes the keypad first, then reports the draft. Back closes the calculator, then the keypad, then dismisses; a dismissal reports nothing.
  - `tooMuch`: 80 and 120 → "Shares exceed the total by 20.00 zł", "Done" disabled.
  - `anotherCurrency`: EUR bill, PLN debt → "85.40 zł will be recorded, rate 4.27 from Dec 23"; the keypad shows both amounts; the right one typed 86, the pill "At the rate: 85.40 zł" returns; no rate → the right amount is empty and "Done" is disabled until it is typed.
  - `divisionByZero`: "Done" is disabled while the calculator shows the error; closing it puts the earlier share back.
  - `rotation` (StateRestorationTester) keeps ticks, the typed share and the open keypad.
  - `smallScreen`: 320×640 at font scale 1.0 and 2.0, five people, keypad open: Done, the keys, the amount and the edited person's row are visible or reachable by scrolling; nothing is cut.
- [ ] **Step 2: implement.** `FinoraSheet` + `SheetHeader`; one `GroupedCard` of `SelectableRow(icon, title, subtitle, value = AmountPill)`, warnings under the row's texts. Order of people without a query: `rows`; with a query: `AccountPickerModel.matches`. The list takes the room that is left (`weight(1f, fill = false)`, at least one row) and scrolls to the edited row. Keypad half: caption, `EditorAmount` with `AmountCaret` centered and `CalculatorToggle` at its end; a row of `FilterPill`s Equal, ½, ⅓, ¼ that scrolls sideways, with `SegmentedPill(symbol, %)` fixed at the end; `AmountEntryPad(quickRow = that row, keyHeight = editorLayoutFor(…).keyHeight)`. With another currency: two equal boxes "Denys's share → Recorded as debt" instead of the caption and amount; for the right one the pills give way to one centered `FilterPill` (active while the amount is at the rate). Heights change with `FinoraMotion`, instantly under reduce motion.
- [ ] **Step 3: strings.** `split_sheet_title` (Split %1$s / Разделить %1$s), `split_me` (Me / Я), `split_rule_equal` (equally / поровну), `split_rule_exact` (exact amount / точная сумма), `split_equal` (Equal / Поровну), `split_share_of` (%1$s\'s share / Доля %1$s), `split_recorded_as_debt` (Recorded as debt / Запишется в долг), `split_will_record_at_rate` (%1$s will be recorded, rate %2$s from %3$s / запишется %1$s, курс %2$s от %3$s), `split_will_record` (%1$s will be recorded / запишется %1$s), `split_at_rate` (At the rate: %1$s / По курсу: %1$s), `split_enter_recorded` (Enter the amount in %1$s / Введите сумму в %1$s), `split_too_much` (Shares exceed the total by %1$s / Доли больше суммы на %1$s), `split_not_recalculated_short` (not recalculated / не пересчитана), `split_change_share` (Change the share / Изменить долю).
- [ ] **Step 4:** previews (list, keypad, another currency, too much; light and dark), UNIT, DEVICE `ui.split.SplitSheetTest`; commit "Split sheet".

### Task 10: The split in the expense form

**Files:** create `SplitShelfRow.kt`, `T/ui/operations/SplitFormTest.kt`, `A/SplitFormDeviceTest.kt`, `A/ui/operations/SplitShelfRowTest.kt`; modify `TransactionEditViewModel.kt`, `TransactionDraftValidator.kt` (three errors), `UnsavedChanges.kt`, `ExpenseIncomeDetails.kt`, `ExpenseIncomePickers.kt`, `TransactionEditScreen.kt`; tests that build the view model (`EditorTabSwitchTest`, `TagSuggestionsWiringTest`, `RepeatPrefillTest`, `PresetAccountTest`, `NewDebtFormTest`, `A/QuickDebtTest`) and `UnsavedChangesTest`.

**Interfaces:** `TransactionEditViewModel` gains `rateRepository: RateRepository`. `TransactionEditUiState` gains:

```kotlin
val split: SplitDraft? = null; val rates: RateTable = RateTable.EMPTY
val splitPayerId: Long? = null                       // the saved split's payer: it may stay even if it became a debt
val resolvedSplit: ResolvedSplit?                    // null without a split, a valid amount or for an income; the paying account is never among its people
val splitPeople: List<PickableAccount>               // active debts, new people and the accounts already in the split, without the paying one
val splitRow: SplitRowState
sealed interface SplitRowState { Hidden; NoAmount; Empty; FromDebt; data class Shared(val split: ResolvedSplit) }
data class BalanceChange(val account: Account, val money: Money)      // deleteBalanceChanges: List<BalanceChange> replaces deleteBalanceChange
fun TransactionEditViewModel.onSplitChange(split: SplitDraft?, newDebts: List<NewDebt>); fun onRemoveSplit()
```

New errors: `SPLIT_FROM_DEBT`, `SPLIT_TOO_MUCH`, `SPLIT_AMOUNT_MISSING`; the save button names them like the other blockers.

- [ ] **Step 1: `SplitFormTest`** (real view model over mocks, as `NewDebtFormTest`):
  - `rowStates`: income → Hidden; a debt chosen, no split → Hidden; empty, zero or malformed amount → NoAmount; 180 → Empty; split → Shared 60/60/60; a debt chosen with a split → FromDebt, `SPLIT_FROM_DEBT`, and `onRemoveSplit` clears both.
  - `savedSplitWhosePayerBecameADebt` opens as Shared and can be saved; choosing another debt is FromDebt.
  - `totalChanged`: 180 → 210 with Denys 80 → 65/80/65, Denys stale, `canSave`. 180 → 70 → `SPLIT_TOO_MUCH`; back → fine.
  - `currencyChanged`: Main card → EUR account: numbers stay, typed ones stale, the PLN debt converted at the latest rate, a EUR debt no longer converted; no rate → `SPLIT_AMOUNT_MISSING`; back to PLN: exactly as before.
  - `payerIsRemovedFromPeople`: the paying account becomes a person of the split → they are out, the rest re-divided; another account → they are back.
  - `switchingKinds`: expense → income → expense keeps the split, income saves without it and creates no person of the split; expense → transfer → expense keeps it.
  - `newPeople`: one created in the sheet is saved in the same `withNewDebts` call and their id resolved in the split; one with a share of 0, or unticked before saving, is not created; choosing another paying account doesn't drop them (`keepOnly` counts split people).
  - `unsavedChanges`: a split alone counts; opening the sheet and "Done" without a change doesn't.
  - `addAnother` starts the next entry without a split. `duplicate` and `repeatLast` copy ½ and typed shares, leave out an archived Anna, and use the latest rate.
  - `noteOnlySavesTheSameAmounts`: the `SplitWrite` of an unchanged saved split equals what was read.
  - `deleteListsEveryBalance`: Main card +180, Denys −60, Anna −60; an ordinary expense has one line.
- [ ] **Step 2: device tests.**
  - `SplitFormDeviceTest` (view models over a real database): the restaurant with a new person gives the spec's balances; editing 180 → 210; a 20 EUR share on a PLN debt saves 85.40, a new rate in the table and an edit of the note leave it, an edit of the share to 25 gives 106.75.
  - `SplitShelfRowTest`: the row is last, under Tags; "Split / With whom"; disabled with "Enter the amount first"; "my share 60.00 zł" over "Denys 60 · Anna 60"; "⚠ Denys: 80 zł not recalculated"; "Shares exceed the total by 20.00 zł" in `error`; "An expense from a debt can't be split" with "Remove shares"; a tap opens the sheet and dismissing it changes nothing; font scale 2.0 on 320dp.
- [ ] **Step 3: implement.** Rates join the view model's `combine` nested with an existing flow. The row is a `ShelfRow` after `TagsShelfRow` (`AppIcons.People`; tinted `primary` once split), warnings as `WarningLine`s in `below`. The sheet opens from `ExpenseIncomePickers`, so both the create and the edit screen get it. The delete dialog: one change → today's text; several → "The expense and its shares will be deleted. Balances will change:" and a line per account.
- [ ] **Step 4: strings.** `split_row` (Split / Разделить), `split_row_done` (Split / Разделено), `split_with_whom` (With whom / С кем), `split_my_share_value` (my share %1$s / моя доля %1$s), `split_needs_amount` (Enter the amount first / Сначала введите сумму), `split_from_debt` (An expense from a debt can\'t be split / Расход с долга нельзя разделить), `split_remove` (Remove shares / Убрать доли), `split_not_recalculated` (%1$s: %2$s not recalculated / %1$s: %2$s не пересчитаны), `transaction_form_delete_split_body` (The expense and its shares will be deleted. Balances will change: / Расход и доли будут удалены. Балансы изменятся:).
- [ ] **Step 5:** UNIT, DEVICE the two classes, `QuickDebtTest`, `ui.operations.*`, `ui.LargeFontScreensTest`; commit "Split an expense from the form".

### Task 11: The account deletion dialog

**Files:** modify `FinoraChoiceAlert.kt`, its catalog entry, `AccountViewModels.kt`, `AccountDetailScreen.kt`; tests `A/ui/accounts/AccountDeleteDialogTest.kt` (new), view model tests that mock `AccountRepository`.

**Interfaces:** `FinoraChoiceAlert(…, text: String? = null, destructive: Boolean = false, body: (@Composable () -> Unit)? = null)`; `AccountDetailUiState.Loaded.deletion: AccountDeletion?` replaces the count passed today.

- [ ] **Step 1: device tests:**
  - Denys: title "Delete the account Denys?", "2 expenses stay. Denys's share, 85.00 zł, becomes yours, so your spending grows by as much.", "1 transfer is deleted. Main card: −50.00 zł.", "To keep the history, archive the account instead."; Delete, Archive, Cancel each do only their own thing; Archive doesn't ask again.
  - An archived Denys: no Archive button. Shares in two currencies: "85.00 zł and 20.00 €".
  - Main card: today's text plus "2 of them are shared: Denys −35.00 zł, Anna −60.00 zł."
  - An account without splits: today's dialog, word for word.
  - 320×640 at font scale 2.0: the text scrolls, all three buttons are visible.
- [ ] **Step 2: implement.** The three-button dialog only when the account has shares; its first button is `PrimaryButton(destructive = true)`. The paragraph about schedules stays in every variant.
- [ ] **Step 3: strings** (plurals for expenses and transfers): `account_delete_named_title` (Delete the account %1$s? / Удалить счёт %1$s?), `account_delete_expenses_stay` (%1$d expense stays, expenses stay / %1$d расход останется, расхода останутся, расходов останется), `account_delete_share_to_me` (%1$s\'s share, %2$s, becomes yours, so your spending grows by as much. / Доля %1$s, %2$s, станет вашей, и ваши траты вырастут на столько же.), `account_delete_transfers` (%1$d transfer is deleted … / %1$d перевод удалится …), `account_delete_others` (the account's own incomes and expenses), `account_delete_archive_hint` (To keep the history, archive the account instead. / Чтобы сохранить историю, уберите счёт в архив.), `account_delete_shared` (%1$d of them is shared: %2$s … / …).
- [ ] **Step 4:** UNIT, DEVICE `ui.accounts.*`, commit "Account deletion explains what happens to shared expenses".

### Task 12: Documents

- [ ] **Step 1:** `docs/ui-design-system.md`: `AmountPill`, `WarningLine`, `AmountEntryPad(quickRow, fresh)`, `FinoraChoiceAlert(destructive, body)`, the split sheet and its keypad, the share lines of the list and their three other forms, "Paid for…" is neutral, `AppIcons.People`; section 6: an expense counts as my share.
- [ ] **Step 2:** `docs/requirements.md`: §5.2 (an expense may raise debts of others; spending is my share), §8.4, §10.4, §28 and §32 (a share in another currency is the one stored amount a rate may fill in, before saving; it never changes afterwards), §16.3 (`my_share`, `split_of`, `SHARE`), §27 (rules 2 and 8).
- [ ] **Step 3:** README's feature table. Commit "Docs: split expense".

### Task 13: The whole feature, review and PR

- [ ] **Step 1:** UNIT, `lintDebug`, and the full `connectedDebugAndroidTest` at the normal size, then at CI's size (`adb shell wm size 320x640; adb shell wm density 160`), then reset both.
- [ ] **Step 2:** install the debug build, enter the December data by hand and walk every line of the spec's "Done when" and "Changing and deleting", in English and Russian, dark and light, once at font scale 2.0, with TalkBack labels checked in the semantics tree. Screenshots of the form, the sheet, the keypad, two currencies, the list, the filter by Denys, the statistics and the deletion dialog are compared with the mockups.
- [ ] **Step 3:** a fresh reviewer reads the whole branch diff against both specs, and checks that `ui/split` uses nothing of the expense form (#114 will reuse it); fix what it confirms; rerun UNIT and the touched DEVICE classes.
- [ ] **Step 4:** rebase onto the latest `feat/debts-dev` (or `master` once it is merged), rerun UNIT and the split DEVICE classes, push `feat/split-expense-dev`, create the PR with base `feat/debts-dev` (or `master`), link it, and tell the owner. "Issue: #113" without a closing keyword.

| "Done when" | Proved by |
|---|---|
| Restaurant: exact balances and spending | `SplitExpenseRepositoryTest`, `SplitTotalsTest`, `SplitFormDeviceTest` |
| Shares add up, 100/3, three at ⅓, mixed | `SplitCalculatorTest` |
| 180 → 210 with 80: 65/80/65 and two warnings | `SplitCalculatorTest`, `SplitFormTest`, `SplitShelfRowTest`, `SplitSheetTest` |
| 86.5 → 85.5 with the caret | `SplitSheetTest.caretOnDevice` |
| Edit or delete from any row updates all accounts | `SplitExpenseRepositoryTest`, `SplitRowTest` |
| Filter by a debt adds up to its balance | `SplitTotalsTest`, `SplitViewTest` |
| A single account's statistics add up | `SplitTotalsTest` (`reconciles`), `AccountFlowsTest` |
| Deleting Denys: 180 stays, my share 120, said so | `SplitAccountDeletionTest`, `AccountDeleteDialogTest` |
| No split from a debt | `SplitFormTest.rowStates` |
| Backups with and without splits | `SplitBackupTest`, `MigrationV8Test` |
| Font scale 2.0 and 320×640 | `SplitSheetTest`, `SplitShelfRowTest`, `SplitRowTest`, Task 13 |
| 20 EUR on a PLN debt keeps its amount (debts spec) | `SplitFormDeviceTest`, `SplitExpenseRepositoryTest.noteOnly` |
