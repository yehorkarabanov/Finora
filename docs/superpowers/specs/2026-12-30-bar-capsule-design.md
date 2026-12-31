# The tab bar as a capsule

**Why.** The circles of the bar are glass over the backdrop alone, so a list has to melt before it reaches them, and that
reads as a strange gradient. The actions of a held tab rise over that tab, and the finger has to travel to them.

**Goal.** One capsule of the glass of the cards, which grows into the menu of a held tab. Only the height of the finger
picks. All four tabs have actions. Only the Nothing style; the pill of Finora stays as it is.

**Not now.** New screens or new features behind the actions.

**What would make it a failure.** A list that is read through the names of the tabs; an action that needs the finger to
travel sideways; an action picked by accident on a short tap.

## The capsule

- One capsule across the page (16dp from the sides), four tabs with icon and name, the open one lit by a soft pill.
- Material: `Modifier.barSurface`, so what passes behind is blurred. The list no longer melts before the bar.
- A scrolled list folds it, as the circles fold now: the names go, and it becomes narrower and lower.
- A tap on the open tab still sends the wave of light. The add button and messages stand over the capsule (`BarRoom`).

## A held tab

- The capsule grows upwards into the menu: one glass, the tabs at its bottom, the actions as rows over them, the first one
  nearest. A folded capsule unfolds first. The page steps back as it does now.
- The open tab stays lit; the held one is lit faintly.
- The height of the finger alone picks a row. Where the finger is sideways does not matter, and nothing shows that zone.
- Lifted over a row, its action runs. Lifted on the bar or above the top row, nothing happens. A second finger or a touch
  taken away by the system cancels, as now. Each new row gives a tick.
- A row that cannot be used is dimmed and cannot be picked.
- Reduce motion: the menu appears without growing. A screen reader keeps the actions as actions of the tab.

## Actions, nearest first

| Tab | Actions |
|---|---|
| Home | Expense, Income, Transfer |
| History | Search, Repeat last |
| Accounts | New account, Transfer, New event |
| Stats | This month, Last month, Choose period |

- Transfer is dimmed with no active account (the other side may be a new person), Repeat last with nothing to repeat.
- Holding Home or Accounts no longer acts at once: it opens the menu.

**Hints**, a second line in a row, only where the name does not say enough: Repeat last (what, how much, from which
account); This month and Last month (the month and the year).

## Approaches

- **One capsule that grows (chosen).** Nothing shows through between the tabs, and the menu is the same piece of glass.
- Circles of the glass of the cards. Without the melting the list runs under the names.
- A capsule with separate rows over it. Works, but it is several pieces of glass.

For the choice of an action: rows across the page (chosen), against a column in the middle and a column at one side.

## Left to the builder

- The motion of growing and folding, from the values in `FinoraMotion`.
- What a tall text size does with names and hints; names that do not fit are left out, as now.
- The light theme, from the same glass; the owner has seen the dark one only, so show the light one when it is built.
- The names of the files (`CircleNavBar` and `HeldTab` will not be circles any more), `docs/ui-design-system.md`, the guide
  where it shows or describes holding a tab.
