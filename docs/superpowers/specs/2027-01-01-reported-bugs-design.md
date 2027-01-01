# Seven reported bugs

Approved on 1 January 2027. Issues #164, #169, #170, #171, #173, #174 and #184. #161 (a translation) is not part of it.

**Why.** Small faults seen while using the app on a phone, most of them in the Nothing look.

**What changes**

| Issue | Was | Is |
|---|---|---|
| #174 | A card that goes out at the top of a list is cut straight | It keeps round corners, each card of a pair too. Home, Transactions, Accounts, Statistics |
| #164 | Rows show over the date that is held at the top | They end at the top of the date, along its corners. When they begin to go behind it, its lower corners grow with them, so no gap opens between the two |
| #173 | The bar stands 16dp from the edge, the page 20dp | The page of a look with widgets stands at 16dp (`pageMargin`): cards, titles, search, pills, the add button |
| #171 | A swipe moves the whole period pill | The name alone moves |
| #170 | Only its button closes the search | It closes with the keyboard when it is empty. With text it stays: it says why the list is short |
| #169 | The note about the amount filter stays | It is a snackbar |
| #184 | Restoring a file replaces the theme and the style | Those chosen on this phone stay; what was not chosen comes from the file |

**Not wanted.** The Finora look does not change, but for #169, #170's rule (its search is always there) and #184. Sheets keep their
20dp.

**Approaches**

- *Corners:* one round mask over the list is simpler, but leaves the inner corners of two cards side by side square and cuts
  the buttons of a title that scrolls. Chosen: each card rounds itself at the edge, in `cardSurface`, so screens need only a
  `RoundTop` around their list.
- *Margin:* the bar at 20dp would be one line, but its labels have little room already. Chosen: the page at 16dp.
- *Look after a restore:* keeping it always would lose it on a new phone. Chosen: only what was chosen here is kept.
