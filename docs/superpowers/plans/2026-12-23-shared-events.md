# Shared Events Implementation Plan

**Goal:** Put my purchases and other people's into one event, keep it visible until everything is split, and split it by
hand or with the answer of any AI chat, using the split expenses and debts that already exist.

**Architecture:** An event groups purchases. Mine is an ordinary expense plus a link; someone else's is a draft that lives
only in the event's own tables, so no balance or total can see it. `EventSplitPlanner`, a pure function, turns "who shares
what" into everything a split would write and what stops it: the split page draws it and the save writes exactly it. The
AI's answer only becomes the same `SplitDraft`s a person would set in the sheet. The state of a purchase is worked out from
what is stored, so an expense edited or deleted elsewhere can't leave the event with a wrong one.

**Tech Stack:** as in the [split expense plan](2026-12-23-split-expense.md). No new dependencies.

**Spec:** [2026-12-23-shared-events-design.md](../specs/2026-12-23-shared-events-design.md).

## Global constraints

- Database version 11 (9 and 10 went to payments from several accounts), an auto-migration that only adds tables.
- Adding, changing or deleting a draft changes no balance and no statistic.
- A split is written together or not at all, debts of new people included.
- The AI's answer never contains anybody's total, and nothing is written without the owner's tap on the split page.
- The app sends nothing: the prompt leaves it only by the owner's copy or share.
- UI follows `docs/ui-design-system.md`. A new component gets its own file in `designsystem/`, a catalog entry and a line
  in the document before a screen uses it. One split sheet, one keypad, one search-and-add field.
- Every string in `values/` and `values-ru/`.

## Storage

| Table | Holds |
|---|---|
| `event` | name, `code` (ties an answer to its event), created |
| `event_person` | event, name, color, `account_id` (their debt; empty until a split needs one; emptied when the debt is deleted) |
| `event_purchase` | event, and either `operation_id` (my expense; the row goes with it) and `only_mine`, or a draft: `payer_id`, amount, currency, date, note, category, and after a split `my_share_minor`, `my_rule`, the rate it was converted at, `expense_id` (my share as an expense from the payer's debt; emptied when it is deleted) |
| `event_share` | shares of the others in someone else's purchase, the payer's included |

**A purchase is split** when: mine — the expense has shares, or `only_mine`; someone else's — `my_share_minor` is set and
either 0 or its expense still exists.

## Decided here

| Question | Decision |
|---|---|
| The payer in someone else's split | Takes the place "me" has in an expense: the first row, what nobody took, and the rounding. |
| Ids in the split sheet | People of an event get stand-in accounts with ids from `1 shl 40`, me included, so they never meet a real account or a new debt. |
| Existing debts that aren't in the event | Found by typing in the sheet, not listed. Choosing one adds the person to the event. |
| An answer's shares | One part with equal weights becomes "equally", so it follows a later change of the total. Anything else becomes exact amounts. |
| The example in the prompt | Has a code no event can have, so pasting the prompt itself is recognized and never applied. |
| Several answers in one paste | The last one counts. |
| Splitting someone else's purchase again | Keeps what was changed in the expense since: category, note, date, tags, and the account when I paid from my own. The amount in another currency stays while my share does. |
| The app is killed while the owner talks to an AI | The page's choices are in the saved state, so it comes back as it was. |
| An answer that is broken or cut off | Refused, even when an older one in the same text could be read. |
| My purchase was paid from several accounts | It is one purchase, tied to the payment's first expense. A split is divided over the accounts as the expense form does it; when the main account is deleted, the purchase moves on with the rest of the payment. |
| A debt is deleted and the expense is mine alone again | It counts as split (`only_mine`), as the split spec makes the share mine. |

## Tasks

- [x] 1. Database 11: entities, DAO, invariants, known schema, migration test
- [x] 2. Domain: event, result, planner; unit tests with the New Year example
- [x] 3. Domain: prompt and answer; unit tests
- [x] 4. `EventRepository`, `OperationRepository.setSplit`, account and category deletion, CSV; device tests
- [x] 5. Design system: icons, `Avatar`/`AvatarStack`, `CountBadge`, `NumberedStep`, `ScrollableText`; catalog and document
- [x] 6. The split sheet with another payer and people found by typing
- [x] 7. Events list, event form, Home section, More tile
- [x] 8. Someone else's purchase
- [x] 9. The event
- [x] 10. The split page
- [x] 11. The AI sheet
- [x] 12. The expense form's "Event" row, the mark in lists, expenses added from the event
- [x] 13. Demo database, documents, review, device pass at 320x640 and font scale 2.0
