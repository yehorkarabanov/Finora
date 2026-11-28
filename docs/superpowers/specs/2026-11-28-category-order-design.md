# Category order: edit mode on the Categories screen

Follows `2026-11-27-account-order-design.md` (account order, DB v6) and builds on what it shipped:
`ReorderableColumn` in `designsystem/component/list/`, the edit-mode pattern on the Accounts tab, and the
`MIGRATION_5_6` / `KnownSchemas` pattern. Size: a project.

## Intent

Users want to arrange their categories themselves, for two reasons:

1. The ones they use most sit near the top, so they find them faster in the category picker when adding a
   transaction.
2. Related categories sit next to each other (for example Transport next to Travel), so the list reads as
   groups.

Both are mostly about the top-level order, and second about the order of subcategories inside a parent. The
order is stored and used wherever the category tree is shown.

## Goals / non-goals / anti-goals

- Goals
  - Reorder top-level categories among themselves, per type (Expense, Income, Transfer).
  - Reorder subcategories among their siblings under the same parent, at every level (up to `MAX_DEPTH = 3`).
  - Persist the order. Every place that shows the category tree uses it.
- Non-goals
  - Moving a category to another parent by dragging. The category form already changes the parent. *(agreed)*
  - Any automatic ordering (by usage, by name).
  - Changing the order of the "recent" category chips in the forms (they stay by recency) or the Statistics
    category drill-down (it stays by amount).
- Anti-goals
  - A drag that starts by accident while scrolling.
  - A drag that silently changes a category's parent.

## Data

- `category.position INTEGER NOT NULL DEFAULT 0`, added by a manual `MIGRATION_6_7` (DB version 7), the same
  way as `MIGRATION_5_6`. A position is the index among siblings: same `type`, same `parent_id` (top-level =
  `parent_id IS NULL`).
- Backfill keeps today's order (id order within each sibling group):

  ```sql
  UPDATE category SET position = (
      SELECT rn FROM (
          SELECT id, ROW_NUMBER() OVER (PARTITION BY type, parent_id ORDER BY id) - 1 AS rn FROM category
      ) r
      WHERE r.id = category.id
  )
  ```
  (SQLite puts all NULL `parent_id` rows in one partition, which is what top-level needs.)
- Register the v7 identity hash in `KnownSchemas.identityHashes` (export/import fail without it; this bit
  the account-order work). Older backups migrate through the chain and get the same result.
- `CategoryDao.observeAll` and `getAll` switch from `ORDER BY id` to `ORDER BY position, id`. `CategoryTree`
  keeps input order for both roots and children (it builds them with `filter`/`groupBy`), so the order reaches
  every tree consumer without further changes. Check for any re-sort downstream of the DAO, as the account
  work did.
- New positions go last among the new siblings: `MAX(position) + 1` over categories with the same type and
  parent (`COALESCE(..., -1) + 1`). This applies to:
  - creating a category in the form;
  - changing its parent in the form (it goes last under the new parent; the old siblings keep their
    positions, gaps are fine);
  - the default categories seeded on first launch: each sibling group gets `0..n-1` in seed order, so the
    defaults look the same as today.
- Deleting a category leaves gaps among its siblings; positions do not have to be dense or unique. When a
  deleted parent's children move up to its parent (`reparentChildren`), they go last there, in their old
  order. *(my call: the alternative, leaving them with clashing positions, sorts them by id among the new
  siblings, which looks random)*
- MoneyManager importer (`scripts/move-db`): no change. It writes a v4 backup whose category ids follow the
  default order, so the migration chain gives the same order as the seeded defaults.
- Saving an order: one call writes every sibling group the user changed, in one transaction. For each group it
  writes `0..n-1` by the drafted id order, and only to rows that are still in that group (same type and parent
  as when the draft was taken), so a category moved or deleted elsewhere in the meantime is skipped and the
  save never fails. While the mode is open, a category that joins a group (created elsewhere, for example by
  a restore) shows after the drafted ones, as on Accounts. *(my call)*

## UI (per `docs/ui-design-system.md`)

```
Categories            [⇅] [+]          Categories                 [Done]
[ Expense | Income | Transfer ]        [ Expense | Income | Transfer ]
┌────────────────────────────┐         ┌────────────────────────────┐
│ ▣ Food        4 subcat ⌄ ⋯ │         │ ▣ Food                ⌄  ≡ │
│    ▢ Groceries           ⋯ │   →     │     ▢ Groceries          ≡ │
│    ▢ Restaurants         ⋯ │         │     ▢ Restaurants        ≡ │
│ ▣ Transport              ⋯ │         │ ▣ Transport           ›  ≡ │
│ ▣ Travel                 ⋯ │         │ ▣ Travel              ›  ≡ │
└────────────────────────────┘         └────────────────────────────┘
```

- **Entering:** a new `RoundIconButton` with `AppIcons.Reorder` in the top bar, left of Add. It shows when the
  current type has at least one sibling group of two or more categories. *(my call)* There is **no long-press
  shortcut** here, unlike Accounts. *(my call: the mode collapses the tree, so a long-pressed subcategory
  would vanish from under the finger, and the normal rows already own taps and a menu)*
- **In the mode:**
  - The top bar shows a "Done" `TextAction` instead of the two buttons.
  - The type tabs stay usable. Switching tabs keeps the mode on; the draft covers all three types and is
    saved once on exit. *(my call)*
  - Entering collapses every parent. On exit the expansion the user had before comes back. *(my call)*
  - Rows are compact: the icon badge (sizes by level as today), the name, the chevron for parents with
    children, and a trailing drag handle. No subcategory count, no "more" menu. Tapping the row does nothing;
    the chevron still expands and collapses.
  - One `GroupedCard` holds the tree, with the existing divider between top-level groups.
- **Dragging (approach 1, chosen):** nested `ReorderableColumn`s.
  - The top level is one `ReorderableColumn` of the type's root categories. Each slot draws the root row and,
    when it is expanded, a nested `ReorderableColumn` of its children, indented as today. Level 3 nests the
    same way inside a level-2 slot.
  - Dragging a parent carries its open subtree with it, because the subtree is part of its slot.
  - A row only moves among its siblings. Dropping never changes the parent.
  - In the mode the handle drags right away. A long press on a row also drags it, as in `ReorderableColumn`
    today, but only within its own list; an inner drag must not also start the outer one.
  - Lift, slide, haptics and reduce motion are `ReorderableColumn`'s: opaque lifted surface, 1.03 scale,
    `settle()` slides, `LongPress` on pick-up and `TextHandleMove` per slot, snap and no scale under reduce
    motion.
- **Auto-scroll:** with 14 default expense roots (and more after an import), the list is taller than the
  screen. Holding the lifted row near the top or bottom edge of the visible list scrolls it, and the target
  slot follows. This is added to `ReorderableColumn`, so Accounts gets it too.
- **Saving:** on "Done", on system back, or when the screen leaves composition. Nothing is written while
  dragging. No discard prompt.
- **Accessibility:** each row in the mode has the custom actions "Move up" / "Move down" within its siblings
  (reusing `accounts_move_up` / `accounts_move_down` would read wrong in code; add category-neutral strings or
  rename the existing ones). Row semantics follow `ReorderableColumn`'s merged-node rule; the chevron must stay
  reachable as its own action ("Expand" / "Collapse" custom action on the merged row, or a separate node).
- **Docs:** update the `ReorderableColumn` row in `docs/ui-design-system.md` §4/§5 for nesting and
  auto-scroll, and note the categories edit mode next to the accounts one.

## Where the order shows

Every view built from `CategoryTree` in tree order: the Categories screen, `CategoryTreePicker` (transaction
and transfer forms, the delete-reassign sheet, the category form's parent picker), the Transactions and CSV
export category filter sheets, and search results inside the picker (they keep tree order). Recent chips and
the Statistics drill-down keep their own orders (non-goals).

## Tests

- Migration test: positions follow id within each `(type, parent)` group; other columns unchanged; empty
  table; full chain from v1.
- DAO/repository: tree order follows position then id; a new category goes last among its siblings;
  reparenting in the form puts it last under the new parent; `reparentChildren` on delete appends in old
  order; the save skips rows no longer in their drafted group; seeded defaults get `0..n-1` per group.
- `ReorderableColumn`: nested lists drag independently (an inner drag doesn't move the outer list); auto-scroll
  moves the list and the target.
- View model: draft per sibling group, saves only changed groups, idempotent finish.
- Screen: button visibility rule, mode chrome, tabs keep the mode, collapse on enter and restore on exit,
  chevron works in the mode, row taps do nothing, Done/back/dispose save once, a11y actions.

## Approaches

1. **Collapsed tree, nested drag lists** (chosen). One screen, the structure stays visible, dragging a parent
   carries its subtree. Costs care with nested gestures.
2. **One level at a time.** The mode shows top-level categories; tapping one replaces the list with its
   children and a back header. Simpler (no nesting), but hides the rest of the tree while ordering children and
   adds navigation.
3. **Subcategory order inside the category form.** Rejected: splits one feature across two screens.

## Left to the builder

- How `ReorderableColumn` exposes auto-scroll (for example an optional scroll state or scroll callback from the
  host `LazyColumn`), the edge size and speed, and how nested columns keep their gestures apart.
- The shape of the draft in the view model and of the save API (one map of `(type, parentId) -> ids` is
  enough).
- Exact strings (EN/RU) for the button, the a11y actions and any expand/collapse action.
- Whether the Accounts tab keeps its own strings or moves to shared reorder strings.
