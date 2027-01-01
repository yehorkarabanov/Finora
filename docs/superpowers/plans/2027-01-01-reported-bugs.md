# Seven reported bugs: plan

**Spec:** `docs/superpowers/specs/2027-01-01-reported-bugs-design.md`

1. **Page margin** (#173). `pageMargin` in `theme/LayoutLook.kt`, used for every horizontal margin of a page; `TopBarBleed` follows it.
   Check: no picture of the Finora look changes.
2. **Round top** (#174, #164). `RoundTop`, `CardEdge` and `roundAtEdge` in `component/layout/RoundTop.kt`; `RoundTop` cuts
   the corners of the whole list; the rows of a day end at its `SliceHeader`. Check: `RoundTopTest`, previews of scrolled Home and Transactions.
3. **Period pill** (#171). The offset of the finger is on the name only. Check: `PairedControlsTest`.
4. **Search and amount** (#170, #169). `EmptySearchEffect`; `onAmountUnavailable` shows a snackbar. Check: `TransactionsWidgetsTest`.
5. **Restore** (#184). `BackupImporter.keepLook` before the checksum. Check: `BackupLookTest`.
6. `docs/ui-design-system.md`, the pictures in both looks and with large text, the unit suite once, the PR.
