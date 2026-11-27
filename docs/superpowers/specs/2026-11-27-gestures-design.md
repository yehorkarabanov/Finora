# Gestures: swipe between tabs and shortcuts

Issue: #23, plus four gestures the owner approved during brainstorming. Size: small-to-medium change.

## Intent

Move around the app and start common actions with one gesture instead of reaching for the bottom bar.

## 1. Swipe between tabs (#23)

**Behaviour:** on a tab's **main screen**, a horizontal fling switches to the neighbouring tab in bar order: Dashboard ↔
Transactions ↔ Accounts ↔ Statistics. Finger moving left → the tab to the right. There is no wrap-around at the ends.
Sub-screens (account details, filtered lists, forms) ignore the gesture. *(my call)*

**Approaches:**
1. A pager that holds the four tab screens — rejected for now. It means restructuring the Nav3 shell, which keeps a
   separate history per tab, keeping all four main screens loaded, and the Dashboard chart's swipe falling through to
   a tab switch at the current period.
2. **A fling detector that switches tabs** — chosen. Nav3 is untouched, and inner scrollers keep their swipes.
3. Pager later — possible if option 2 feels flat on a device.

**Design:**
- A `Modifier.tabSwipe(onPrevious, onNext, enabled)` on the shell's content area, enabled only when
  `navigator.currentRoute` is the current tab's root. It reacts to a horizontal drag that **no child consumed**:
  nested scroll post-scroll/post-fling, so the chip rows (`LazyRow`, `horizontalScroll`), the Dashboard chart's
  `HorizontalPager`, the `WaveChart` scrub and sheets all keep their own gestures. Trigger thresholds: horizontal
  distance ≥ 25% of the width **or** fling speed ≥ the platform minimum fling velocity, with horizontal movement
  greater than vertical.
- Calls `navigator.selectTab(Tab.entries[i ± 1])`. The tab transition in `NavTransitions.kt` slides in the swipe's
  direction. With reduce motion it crossfades, as tab changes already do.
- The system edge back gesture is left alone: Android takes it before the app sees it.
- Haptic: `GestureThresholdActivate` when a switch triggers.

## 2. Long-press the add button: repeat the last transaction

- A long press on the shell FAB (`AddFab` gets an `onLongClick`) opens the transaction editor **prefilled** from the
  most recent non-opening operation: same type, account(s), category, tags, amount and description, with the date and
  time set to now. The user confirms with Save. Nothing is saved automatically. *(my call: a long press that silently
  creates money records is too easy to trigger by accident)*
- With no transactions yet, the long press behaves like a tap. Haptic `LongPress`.

## 3. Long-press a bottom-bar tab: that tab's quick action

`FinoraNavBar` items get `onLongClick`. The tab is selected first, then:

| Tab | Quick action |
|---|---|
| Transactions | focus the search field (keyboard up) |
| Accounts | open the new-account form |
| Dashboard | open the add-expense editor *(my call)* |
| Statistics | open the period picker *(my call)* |

Each item announces its action to accessibility as a custom long-press label. Haptic `LongPress`.

## 4. Swipe the period title on Statistics

A horizontal swipe on the period title in `StatisticsHeader` moves one period back or forward: month in month mode,
year in year mode, and for a custom range a shift by its own length. *(my call)* It never goes past the current period,
just like the existing arrows and picker. The title slides with `FinoraMotion.settle()` and crossfades with reduce
motion. This counts as a consumed child gesture, so it never also switches tabs.

## 5. Pull down on Transactions to focus search

When the Transactions list is at the top, pulling down further (overscroll ≥ 64dp) focuses the search field and opens
the keyboard, with a small "release to search" hint that follows the pull. It's a no-op when the list isn't at the top.

## Docs and tests

- Add a "Gestures" subsection to `docs/ui-design-system.md` §5 listing all five gestures, their haptics and their
  reduce-motion fallback.
- Unit tests for the pure parts: the swipe threshold decision, the prefill mapping for "repeat last", and the
  Statistics period shifting.
- Device check: chip rows and the Dashboard chart don't switch tabs; sub-screens don't.

## Left to the builder

The exact nested-scroll wiring; the overscroll implementation (`OverscrollEffect` or `nestedScroll` connection); the
strings (EN/RU).
