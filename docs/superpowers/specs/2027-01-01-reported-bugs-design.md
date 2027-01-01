# Seven reported bugs

Approved on 1 January 2027. Issues #164, #169, #170, #171, #173, #174 and #184. #161 (a translation) is not part of it.

**Why.** Small faults seen while using the app on a phone, most of them in the Nothing look.

**What changes**

| Issue | Was | Is |
|---|---|---|
| #174 | A card that goes out at the top of a list is cut straight | The list has round corners there as a whole: two cards side by side are straight where they face each other. Home, Transactions, Accounts, Statistics |
| #164 | Rows show over the date that is held at the top | They end at the top of the date, along its corners. When they begin to go behind it, its lower corners grow with them, so no gap opens between the two |
| #173 | The bar stands 16dp from the edge, the page 20dp | The page of a look with widgets stands at 16dp (`pageMargin`): cards, titles, search, pills, the add button |
| #171 | A swipe moves the whole period pill | The name alone moves |
| #170 | Only its button closes the search | It closes with the keyboard when it is empty. With text it stays: it says why the list is short |
| #169 | The note about the amount filter stays | It is a snackbar |
| #184 | Restoring a file replaces the theme and the style | Those chosen on this phone stay; what was not chosen comes from the file |

**Added on review.** In the same way the page ends at the lower edge of the capsule (`endsAtBar`): nothing is seen between the bar
and the edge of the screen.

**Not wanted.** The Finora look does not change, but for #169, #170's rule (its search is always there) and #184. Sheets keep their
20dp.

**Approaches**

- *Corners:* first each card rounded itself at the edge. Seen in the app, it was not what was wanted: as on the home screen of a
  phone, the screen is round, not each card. Chosen: one round mask around the list, in `RoundTop`.
- *Margin:* the bar at 20dp would be one line, but its labels have little room already. Chosen: the page at 16dp.
- *Look after a restore:* keeping it always would lose it on a new phone. Chosen: only what was chosen here is kept.
