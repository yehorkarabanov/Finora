# Debt Transfer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Somebody paid for me and for others: one record says what I owe them and who owes me their part; in an event everybody can settle through a person of my choice.

**Architecture:** A debt transfer is an ordinary shared expense whose payer is a debt, so only the form is new: there the amount is my part and the added people come on top (`DebtTransfer`). In an event, `SettleRoutes` says who settles through whom; every line of "who owes whom" is led along that way, the part of it that touches me becomes the transfers between debts that "Fewest transfers" writes already, and the rest is worked out for display.

**Tech Stack:** Kotlin, Compose, Room, Hilt, as before. No new dependencies.

**Spec:** [2026-12-29-debt-transfer-design.md](../specs/2026-12-29-debt-transfer-design.md)

## Global Constraints

- Worktree `D:\projects\Finora-debts`, branch `feat/debt-transfer`; merged back into `feat/server`. No push, no pull request without the owner.
- Database version 13, an auto-migration that only adds `event_route`. Never `fallbackToDestructiveMigration`.
- An expense from an account, and a debt that nobody was added to, are entered, stored and shown exactly as before.
- My part never depends on what others get, and theirs never on mine.
- Amounts come only from the domain (`SplitCalculator` through `DebtTransfer`, `SettleRoutes`), never from a composable.
- One sheet body, one keypad, one search field: extract, don't copy. UI follows `docs/ui-design-system.md`; `DesignSystemBoundaryTest` stays green.
- "Debt transfer" / «Перенос долга» / «Перенесення боргу» is the app's text and is never stored.
- Every string in `values`, `values-ru`, `values-uk`, by meaning, not word for word.
- Commit after every task, by path.

**Paths.** `M` = `app/src/main/java/com/yehor/finora`, `T` = `app/src/test/java/com/yehor/finora`, `A` = `app/src/androidTest/java/com/yehor/finora`.

**Commands** (Git Bash, root of the worktree). UNIT: `./gradlew :app:testDebugUnitTest --no-daemon -q '-Pkotlin.compiler.execution.strategy=in-process' --tests 'com.yehor.finora.<Class>'`. DEVICE: `pwsh scripts/device-tests.ps1 '<Class>,<Class>' -Port 5582`, never on emulator-5554, and only while the other thread leaves enough memory.

## Review Focus

- The account is changed from a card to a debt and back while people are in the split: the total and everybody's part stay (Task 2).
- The amount is empty or 0 with somebody added: it saves; empty with nobody added: it doesn't (Task 2).
- Somebody who is added becomes the payer: their line is left out, and it is back once another one pays (Task 2).
- A person routed through me has paid me back already, inside the event or outside: nothing of that is moved again (Task 5).
- Somebody others settle through is removed from the event, or their debt is archived: the lines add up all the same (Tasks 5, 6).

---

### Task 1: The parts of a debt transfer, and the ledger accepts it

**Files:** Create `M/domain/split/DebtTransfer.kt`, `T/domain/split/DebtTransferTest.kt`. Modify `M/domain/split/ExpenseSplit.kt`, `M/data/repo/OperationRepository.kt` (`validateSplit`). Test `A/SplitExpenseRepositoryTest.kt`.

**Interfaces, produces:**
- `object DebtTransfer { fun resolve(mine: Money, people: List<SplitPerson>, currencyOf: (Long) -> Currency, rates: RateTable): ResolvedSplit?; fun part(amount: Money): ShareRule.Exact }` — `part` is an amount that is its own whole, so two of the same amount are equal and none is ever "meant for another total". Null when the sum doesn't fit a `Long`.
- `fun ResolvedSplit.toParts(draft: SplitDraft): SplitDraft` — every rule becomes `part(share)`, `recorded` is kept.
- `fun ExpenseSplit.toParts(draft: SplitDraft?): SplitDraft?` — the same for a saved one, by the ids of the people in the draft.

- [ ] Test: 100 mine, `part` 100 for Igor gives total 200, mine 100, his share and recorded 100, nothing stale; mine 120 gives 220 and still 100; mine 0 gives total 100, `myRule` null; nobody added gives total = mine; an amount in another currency is converted at the rate; two amounts over `Long.MAX_VALUE` give null.
- [ ] Implement over `SplitCalculator.resolve` with the total worked out first.
- [ ] Remove the check "An expense paid from a debt can't be shared" and turn its device test round: −200 on Vadym, +100 on Igor, `my_share_minor` 100, income unchanged, spending +100.
- [ ] UNIT, commit.

### Task 2: The form

**Files:** Modify `M/ui/operations/TransactionEditViewModel.kt`, `UnsavedChanges.kt`, `M/domain/operation/TransactionDraftValidator.kt`. Test `T/ui/operations/DebtTransferFormTest.kt` (new), `SplitFormTest.kt`.

**Interfaces, produces:**
- `TransactionEditUiState.addsUp: Boolean` — an expense, one payer, and it is a debt: the amount is my part and the added people come on top.
- `TransactionEditUiState.myPart: Money?` — what is typed, 0 included, when `addsUp`.
- `TransactionEditUiState.total` — with everybody added when `addsUp`.
- `SplitRowState.Transfer(val split: ResolvedSplit?)`; `SplitRowState.FromDebt`, `TransactionDraftError.SPLIT_FROM_DEBT` and `onRemoveSplit` go. `split_from_debt` stays for events.
- `TransactionEditUiState.paidBy(accountId: Long?): TransactionEditUiState` — used by `onAccountChange`, `onNewDebt`, `onPaymentChange` and `prefilled`.
- `TransactionDraftValidator.validate(..., mayBeZero: Boolean = false)`.

- [ ] Tests, each by name: `theAmountIsMyPart` (100 + Igor 100 writes `amountMinor` 20000, `myShareMinor` 10000, one share of 10000); `partsDontDependOnEachOther` (100 → 120: total 220, Igor 100); `myPartMayBeZeroOnceSomebodyIsAdded` ("" and "0" save with Igor, neither does alone); `theSameRecordWhoeverPays` (card 200 with Igor exact 100 → Vadym: "100.00" and Igor 100 → card: "200.00", Igor 100 exact; the equal split of 180 for three → 60 mine and 60, 60); `whoeverPaysIsNotAdded` (Igor pays: only my 100; Vadym again: 200); `savedTransferOpensWithMyPart`; `aCopyKeepsMyPart` (Igor archived: 100 alone); `anEventsExpenseHasNoRow`; `twoDebtsSwap` (Vadym → Denys changes only the payer); `anotherCurrency` (missing rate asks for the amount).
- [ ] Implement; adapt `SplitFormTest.aDebtCantPayForASharedExpense` and `aSavedSplitStaysWhenItsPayerBecameADebt` to the new rule.
- [ ] UNIT for `ui.operations.*`, commit.

### Task 3: The row, the sheet, the amount

**Files:** Create `M/ui/split/DebtTransferSheet.kt`, `M/ui/operations/DebtTransferShelfRow.kt`, `A/ui/split/DebtTransferSheetTest.kt`. Modify `M/ui/split/SplitSheetState.kt`, `BillParts.kt`, `ShareKeypad.kt`, `SplitSheet.kt`, `M/ui/payment/PaymentSheet.kt`, `M/ui/operations/ExpenseIncomeDetails.kt`, `ExpenseIncomePickers.kt`, `TransactionEditScreen.kt`, `SplitShelfRow.kt`, the three `strings.xml`, `docs/ui-design-system.md`. Tests `T/ui/split/SplitSheetStateTest.kt`, `A/ui/operations/SplitShelfRowTest.kt`.

**Interfaces, produces:**
- `enum class BillMode { SHARED, PAID, ADDED }` in `SplitSheetState.kt`; it replaces `firstHandsOver: Boolean`. With `ADDED` the state's `base` is my part, `total` follows, a tick adds `part(base)` or opens the keypad when that is 0, there is no row for me, and no fractions.
- `DebtTransferSheet(mine: Money, payer: Account, initial: SplitDraft?, people, data, rates, onDone: (SplitDraft?, List<NewDebt>) -> Unit, onDismiss)`.
- `DebtTransferShelfRow(split: ResolvedSplit?, people: List<PickableAccount>, onOpen: () -> Unit)`.

- [ ] State tests: a tick gives my amount; with 0 it opens the keypad with nothing typed; an emptied amount is 0 and is not in the result; a rotation keeps everything; amounts of others stay when one is changed.
- [ ] Implement state and sheet, then row, "my debt" under the amount, the account's balance with the whole total, the text of the deletion.
- [ ] Previews light and dark; device tests for the sheet and the row at 320x640 and at font scale 2.0.
- [ ] UNIT, commit.

### Task 4: Lists

**Files:** Modify `M/domain/operation/SplitView.kt` (file of `splitView`), `M/ui/common/BillLines.kt`, `TransactionRow.kt`, strings. Test `T/domain/operation/SplitViewTest.kt`, `A/ui/common/SplitRowTest.kt`.

**Interfaces, produces:** `TransactionItem.isDebtTransfer: Boolean` (an expense with a split, one payer, and that is a debt).

- [ ] Rows as in "Where it shows" of the spec, for all accounts, only Igor, only Vadym, with and without a note, and with my part 0.
- [ ] Commit.

### Task 5: Who settles through whom, in the domain

**Files:** Create `M/domain/event/SettleRoutes.kt`, `T/domain/event/SettleRoutesTest.kt`. Modify `Event.kt`, `DebtMoves.kt`, `Owed.kt`. Test `EventSettleTest.kt`.

**Interfaces, produces:**
- `data class SettleRoutes(val through: Map<Long, Long> = emptyMap())` with `ME = 0L`; `with(who: Long, through: Long?): SettleRoutes`, `choices(who: Long, everybody: List<Long>): List<Long>`, `isDirect(who: Long): Boolean`, `path(from: Long, to: Long): List<Long>`, `isEmpty`.
- `Event.routes: SettleRoutes`.
- `Event.debtMoves(debtOf)` — all moves the event's rules ask for: first the routes, then the fewest when that is on.
- `Event.resettled(debtOf): Pair<Event, DebtOf>` — the event with its moves made anew; `withFewestTransfers` is `copy(fewestTransfers = true).resettled(debtOf)`.
- `Event.payments(debtOf): Int`.

The way of one line a → b: up from a to the first person both have in common, and down to b; without one, from the top of a to the top of b. If I am on it, between x and y, my accounts change by the move `DebtMove(from = y, to = x)`; at an end of it by the one between the other end and my neighbour. For display a line between others takes the same way with me left out of it, so a move and the line it carries cancel out. Moves of one pair are added up, opposite ones set off.

- [ ] Tests with the New Year of the spec (300, 200, 100 for five): the three rows of its table; 500 random events: everybody's sum stays, whoever is routed has one line up, my lines equal the debts after the moves; back to directly gives the first lines; repaid inside and outside; an archived debt; a debt in euros; me through Vadym; fewest on top leaves the routed ones alone.
- [ ] UNIT for `domain.event.*`, commit.

### Task 6: The rule is stored and followed

**Files:** Modify `M/data/db/Entities.kt` (`EventRouteEntity`: `id`, `event_id`, `person_id` null = me, `through_id` null = me; all three foreign keys cascade), `OperationWithDetails.kt`, `Daos.kt`, `FinoraDatabase.kt` (13), `M/data/repo/EventRepository.kt`. Create `A/MigrationV13Test.kt`. Test `A/EventSettleUpTest.kt`.

**Interfaces, produces:** `EventRepository.setRoutes(eventId: Long, routes: SettleRoutes, now: Long)`.

- [ ] Device tests: the migration keeps events and has no routes; the New Year routed and back leaves balances as before; a later split follows; somebody removed takes the rule along; `InvariantChecker` is content.
- [ ] Check that backup and CSV need nothing (the backup is the database file).
- [ ] Commit.

### Task 7: The event's page

**Files:** Create `M/ui/events/SettleRoutesSheet.kt`, `A/ui/events/SettleRoutesSheetTest.kt`. Modify `EventDetailScreen.kt` (`OwedSection`), `EventDetailViewModel.kt` (`EventDialog.Routes`, `onRoutes`), `OwedSheet.kt`, strings, `docs/ui-design-system.md`. Test `A/ui/events/EventDetailScreenTest.kt`.

- [ ] The row, the sheet with a live result, the button on a line between others.
- [ ] Commit.

### Task 8: Moves in the lists

**Files:** Modify `M/domain/operation/TransactionItem.kt` (`movedIn: String?`, the event's name), `M/data/db/OperationWithDetails.kt`, `M/data/repo/TransactionItems.kt`, `M/ui/common/TransactionRow.kt`. Test `A/EventSettleUpTest.kt`, `A/ui/common/SplitRowTest.kt`.

- [ ] "Debt transfer" with "Igor +40, Vadym −40 · New Year" under it; an ordinary transfer between two debts stays "A → B".
- [ ] Commit.

### Task 9: Nora

**Files:** Create `M/ui/guide/scenes/DebtTransferScene.kt`. Modify `GuideTopic.kt` (`DEBT_TRANSFER` after `EVENTS`, since its last step is about an event), `GuideChapters.kt`, `NoraLines.kt`, `NoraPoses.kt`, `SampleExpenseForm.kt`, `SampleEvent.kt` as needed, `strings_guide.xml` in three languages, `docs/guide.md` if the kit grows.

- [ ] Five steps as in the spec; UNIT `GuideStringsTest`, `NoraLinesTest`; DEVICE `GuideScenesTest`, `GuideLineBreaksTest`.
- [ ] Commit.

### Task 10: Documents, checks, pictures

- [ ] `docs/requirements.md` §5.2, §27 and events, the rule in the split spec, `server/docs/mcp.md` (left out: who settles through whom).
- [ ] All unit tests, lint, the device tests of the classes above, screenshots of the form, the sheet, the list, the event and the chapter.
- [ ] Merge into `feat/server` once its thread has committed what it is changing.
