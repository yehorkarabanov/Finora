# Account order: edit mode on the Accounts tab

Issues: #21, #43 (duplicates). Size: small change (short design).

## Intent

Users want their important accounts first, not in creation order. The order they choose is kept in the database and
used wherever accounts are listed.

## Goals / non-goals

- Reorder active accounts by dragging on the Accounts tab; persist the order.
- Every account list uses that order: the Accounts tab, the account pickers in the transaction and transfer forms, the
  account filter sheets (Transactions, CSV export), and the Dashboard/Statistics account selectors.
- Not in scope: reordering archived accounts, or any automatic ordering (by balance, by usage).
- Anti-goal: a drag that can start by accident while scrolling.

## Approaches

1. **Edit mode on the Accounts tab** (chosen): an explicit button enters it, and a long press on a row is a shortcut.
2. Long press and drag on the normal list, with no mode: nothing shows it's possible, it's easy to trigger while
   scrolling, and it uses up the long press for good.
3. A separate reorder screen: indirect, and one more screen. A sheet was ruled out because `FinoraSheet`'s
   drag-to-dismiss conflicts with dragging rows.

## Data

- `account.position INTEGER NOT NULL DEFAULT 0` is added by a manual `MIGRATION_5_6` (DB version 6), the same way as
  `MIGRATION_4_5`.
- **Existing databases get their positions computed from the current data during the migration**, so after the update
  every account keeps the place it had before (today's order is `id`):

  ```sql
  UPDATE account SET position = (
      SELECT rn FROM (SELECT id, ROW_NUMBER() OVER (ORDER BY id) - 1 AS rn FROM account) r
      WHERE r.id = account.id
  )
  ```
  (minSdk 33 ships SQLite ≥ 3.32, so window functions are available.) A backup restored from an older version goes
  through the same migration and gets the same result.
- New accounts (form, MoneyManager import) get `MAX(position) + 1`.
- Every account query that has `ORDER BY id` switches to `ORDER BY position, id`. Archived accounts keep their
  position, so a restored account returns to its old place. *(my call)*
- Saving an order: `AccountDao.updatePositions(ids: List<Long>)` rewrites the positions `0..n-1` of the active
  accounts in one transaction. Archived accounts keep their values; they don't need to be unique.
- Tests: a migration test (positions follow id, rows unchanged otherwise), DAO ordering, a new account goes last.

## UI (per `docs/ui-design-system.md`)

```
Accounts                [⇅] [⇄]        Accounts                   [Done]
┌──────────────────────────────┐       ┌──────────────────────────────┐
│ ▣ Hello  ~~~~   -3900.00 zł  │  →    │ ▣ Hello · PLN             ≡  │
│ ▣ New    ────       0.00 AMD │       │ ▣ New · AMD               ≡  │
└──────────────────────────────┘       └──────────────────────────────┘
```

- **Entering:** a new `RoundIconButton` (reorder icon, added to `AppIcons`) left of the Transfer button, shown when
  there are ≥ 2 active accounts. A long press on an active row also enters the mode and picks that row up.
- **In the mode:**
  - The title row shows a "Done" `TextAction` instead of the two buttons.
  - The valuation header, the archived section and the shell FAB are hidden.
  - Rows are compact: icon, name · currency, and a trailing drag handle. The sparkline and balance are hidden.
  - Tapping a row does nothing.
- **Dragging:** works inside the single active `GroupedCard`, which is one lazy item, so a plain `Column` drag works
  and no reorder library is needed.
  - The lifted row scales up slightly and is drawn above the others; the other rows slide out of its way with
    `FinoraMotion.settle()`.
  - Haptic `LongPress` on pick-up and `TextHandleMove` on each slot change, matching the wheel ticks.
  - **Reduce motion:** rows snap into place with no slide or scale.
- **Saving:** the order is written once, on "Done", on system back, or when leaving the tab. Nothing is written while
  dragging. There's no discard prompt (principle 8 is about forms, and here the order is the only change). *(my call)*
- **Accessibility:** each row in the mode has custom accessibility actions, "Move up" and "Move down".
- **Docs:** add the reorder-row pattern (and any new component, e.g. `ReorderableColumn`, if it would be reused for
  categories later) to `docs/ui-design-system.md` §4/§5, as `CLAUDE.md` requires.

## Left to the builder

Whether the drag logic goes into a reusable `designsystem` component or stays in `ui/accounts`; the exact scale on lift;
string resources (EN/RU) for the button, "Done" and the accessibility actions.
