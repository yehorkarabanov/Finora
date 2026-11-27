# Swipe between tabs

Issue: #23. Size: small change (short design). Shortcut gestures are in `2026-11-27-gesture-shortcuts-design.md`.

## Intent

Move between the four tabs with one swipe instead of reaching for the bottom bar.

## Design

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

## Docs and tests

- Add a "Gestures" subsection to `docs/ui-design-system.md` §5 for the tab swipe, its haptic and its reduce-motion
  fallback.
- Unit tests for the pure parts: the swipe threshold decision.
- Device check: chip rows and the Dashboard chart don't switch tabs; sub-screens don't.

## Left to the builder

The exact nested-scroll wiring; the exact thresholds after testing on a device.
