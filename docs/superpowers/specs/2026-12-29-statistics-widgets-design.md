# Statistics in widgets

**Why.** The page is one long card after another. The owner likes Home: small widgets, each with one thing to say. But not a
mad number of them: three or four on a page, and nothing said twice.

**Goal.** Expenses and Income of Statistics in the look with widgets. The other look stays as it is.

**Not now.** The tabs Tags and Accounts (they only get the new period pill), the analytics of one account, the keypad.

**What would make it a failure.** A figure without its currency or without saying what it is; a row that hides things past the edge.

## From top to bottom, 12dp apart, 16dp inside

1. Title and the options button; the tabs, as now.
2. The period: one pill with a calendar icon, its name, and two round arrows at the end. The icon and the name open the
   sheet of periods. The arrow forward is faint when there is nothing later. No caret. No row "Week, Month, Year".
3. The sheet of periods gets quick choices for this week, this month and this year beside "Today".
4. The total: what it is, the amount in dots with its currency, and "8% less than October" in words, without a pill. That line
   is there only when comparing is on, as now.
5. The chart by day, as now with its gestures, without the average.
6. Two tiles: "Most expensive day" (red dot, amount, date) and "Average per day" (amount, over how many days). Of a year
   they are about months. Of income the first is the largest day of income, with a dot in the colour of income.
7. "Where it went": one line of dots with the shares, the three largest categories, and "All categories", which unfolds the
   rest in place. A tap on a category goes into it as now; inside a category the whole list is shown.
8. By account and by tag, as now.

## Approaches

- **One widget with a list (chosen).** Familiar, everything can be seen, few widgets.
- A square to swipe: like Home, but shows one category at a time.
- A grid of four squares: more widgets than the owner wants.
- A row that scrolls sideways: hides categories past the edge; the owner doubted it.

For the period: arrows alone do not show that the name can be tapped; the row "Week, Month, Year" is one row more.

## Left to the builder

The figures of the tiles come from the trend that is already loaded. A figure that is not known is a dash. Large text puts the
tiles one under the other, as `WidgetRow` does.
