# Reorder: scroll the list while dragging near its edge

Size: a small change. Fixes the account reorder mode shipped by `2026-11-27-account-order-design.md`;
`2026-11-28-category-order-design.md` builds on it.

## Intent

On the Accounts tab, when the list is taller than the screen, a row dragged from the bottom can't reach the top:
the list doesn't scroll during a drag, so the user has to drop, scroll and drag again. The same will happen with
categories (14 default expense roots). Holding the lifted row near the top or bottom edge should scroll the list.

## Goals / non-goals / anti-goals

- Goal: while a row is lifted, holding it near the top or bottom edge of the visible list scrolls the list in
  that direction. The lifted row stays under the finger and the target slot follows, so one drag can move a row
  from the bottom to the top.
- Non-goal: changing anything else about the drag (lift, slide, haptics, drop).
- Anti-goals: the list scrolling when the finger is not near an edge; the list scrolling past its ends; a jump
  in the lifted row when scrolling starts or stops.

## Behaviour *(my calls)*

- The edge zone is about 64dp at the top and bottom of the visible list area (inside the top bar and the shell
  bottom bar, not the screen edges).
- Speed grows the deeper the finger is inside the zone, from slow at its start to fast at the edge, so a row can
  be placed precisely near the edge and moved fast across a long list.
- Scrolling stops when the finger leaves the zone, when the list reaches its end, or on drop/cancel.
- The target slot updates as the list scrolls even if the finger doesn't move. A `TextHandleMove` tick fires per
  slot change, as today.
- Reduce motion doesn't turn it off; it's driven by the finger, not decorative.

## Approach

`ReorderableColumn` lives inside one lazy item, so it can't scroll the list itself. It gets an optional parameter
for the host's scrolling (for example the host `LazyListState` or a `ScrollableState`), and the drag's travel
counts both the finger's movement and the distance scrolled. Accounts passes its `listState`; categories will do
the same. Without the parameter, behaviour is unchanged (the catalog figure doesn't scroll).

Considered: a separate wrapper around the host `LazyColumn` that watches the drag. Rejected: it would need the
drag state from inside the column anyway, and splits one gesture across two components.

## Tests

- A `ReorderableColumn` inside a scrolling list taller than the screen: holding the lifted last row in the top
  edge zone scrolls the list to the top, and dropping there gives `onMove(last, 0)`.
- No scroll while the finger is outside the zones, and none past the ends.
- Accounts tab: the same check with enough accounts to overflow.

## Docs

Update the `ReorderableColumn` row in `docs/ui-design-system.md` (the scroll parameter and the edge behaviour).

## Left to the builder

The exact zone size and speed curve, how the scroll loop is driven (a frame loop while lifted is enough), and the
parameter's exact type.
