# Gesture shortcuts

No issue yet (suggested together with #23, approved by the owner). Size: small change (short design). Depends on
`2026-11-27-gestures-design.md`: the Statistics title swipe must count as a consumed child gesture there.

## Intent

Start common actions with one gesture: repeat a transaction, jump to a tab's main action, step through periods, and
search.

## Approaches

Each gesture extends an existing component (`AddFab`, `FinoraNavBar`, `StatisticsHeader`, the Transactions list), so
there's one sensible way to build them. A separate gesture layer or a settings screen to configure gestures was
rejected as more than this needs.

## 1. Long-press the add button: repeat the last transaction

- A long press on the shell FAB (`AddFab` gets an `onLongClick`) opens the transaction editor **prefilled** from the
  most recent non-opening operation: same type, account(s), category, tags, amount and description, with the date and
  time set to now. The user confirms with Save. Nothing is saved automatically. *(my call: a long press that silently
  creates money records is too easy to trigger by accident)*
- With no transactions yet, the long press behaves like a tap. Haptic `LongPress`.

## 2. Long-press a bottom-bar tab: that tab's quick action

`FinoraNavBar` items get `onLongClick`. The tab is selected first, then:

| Tab | Quick action |
|---|---|
| Transactions | focus the search field (keyboard up) |
| Accounts | open the new-account form |
| Dashboard | open the add-expense editor *(my call)* |
| Statistics | open the period picker *(my call)* |

Each item announces its action to accessibility as a custom long-press label. Haptic `LongPress`.

## 3. Swipe the period title on Statistics

A horizontal swipe on the period title in `StatisticsHeader` moves one period back or forward: month in month mode,
year in year mode, and for a custom range a shift by its own length. *(my call)* It never goes past the current period,
just like the existing arrows and picker. The title slides with `FinoraMotion.settle()` and crossfades with reduce
motion. This counts as a consumed child gesture, so it never also switches tabs.

## 4. Pull down on Transactions to focus search

When the Transactions list is at the top, pulling down further (overscroll ≥ 64dp) focuses the search field and opens
the keyboard, with a small "release to search" hint that follows the pull. It's a no-op when the list isn't at the top.

## Docs and tests

- Add these four gestures to the "Gestures" subsection of `docs/ui-design-system.md` §5, with their haptics and
  reduce-motion fallbacks.
- Unit tests: the prefill mapping for "repeat last", and the Statistics period shifting (month, year, custom range,
  never past the current period).

## Left to the builder

The overscroll implementation (`OverscrollEffect` or a `nestedScroll` connection); the strings (EN/RU).
