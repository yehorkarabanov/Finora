# Cleanup of the second look (PR 152)

**Why.** The second look added screens quickly. Some data is loaded that nothing shows, some things are drawn twice, and
the same button or card is written out in several places. The app should do less work, and the next component should be
cheaper to write.

**Not a goal:** any visible change. Every preview stays the same to the pixel in both styles (only one Ukrainian phrase
changes). No speedup in numbers is promised: there is no device to measure on.

## Approaches

- **A. One component with a `variant` for everything**, as in shadcn. One name, but pills and cards differ in size,
  touch target and semantics, so the parameters would turn into a list of exceptions.
- **B. One internal base per family, the public names stay as thin variants; an enum where only the tone differs.**
  Call sites hardly change, the differences stay readable. **Chosen.**
- **C. Only remove the copies found in the review.** Least work, but the next pill would be written out again.

## What is done

1. **Queries.** Home's `figures` (3 report queries) and Data's `months` are loaded only while a screen shows them.
2. **Drawing.** A swipe square does not build its pages twice; the wave works out its ring once a frame and not per dot;
   only rows that pass under a pinned header are recorded for the blur.
3. **Copies.** One base for pills, one for pressable things, one `Badge`, `PrimaryButton(tone)`, one text with an arrow,
   one tags field, one `PartialMark`; small helpers that exist twice.
4. **Folders.** Dot drawings that lie among the shared charts move to `designsystem/nothing/`; the shared component keeps
   its name and picks the drawing. `nothing/` and `finora/` still do not know each other.
5. **`designsystem/nothing/CREDITS.md`.** Whose design it is, what inspired it, the licenses of the icons and the font.
6. **Small.** `nora_later` in Ukrainian; the PR description.

## Left for later

Rows with amounts (a visible change) and #153: a flag per feature in place of `hasDots()`, features of the second look
in the first one.

## Checks

Tests of the touched classes, the whole unit suite once, previews before and after in both styles.
