# Debt transfer: taking somebody's debt over

Changes one rule of [split expense](2026-12-23-split-expense-design.md) (#113): an expense paid from a debt could not be
shared. Size: small, plus a chapter of the guide. The model and the look were agreed with the owner on 2026-12-29 on
screenshots of a draft and a mock-up. Points marked *(my call)* were not discussed; check those first.

## Intent

Vadym paid for the owner and for Igor. The owner acts as the middleman: owes Vadym for both and gets Igor's part back from
Igor, so the two of them don't send money to each other. Today only the owner's own part can be written down in the form;
Igor's takes a separate transfer `Vadym → Igor`, which nobody thinks of.

## Goals

- Write it down as one record, in the expense form, while Vadym's debt is the account.
- **My debt first, then somebody else's on top.** Nothing is divided.
- See the whole amount, my part and Igor's part in the list.
- Nora explains it in the guide.

**Non-goals:** taking a debt over from the page of an event (a later task of its own); a button on a debt's page; the
opposite case, Igor paying Vadym directly; suggestions of the server.

**Anti-goals:** a sheet that divides a total, as "Split" does; income or spending that isn't there.

## Approaches

1. **One shared expense paid from the debt** (chosen). Balances, lists, filters, statistics, export and backups already
   work with it; the form gets another way to enter it.
2. An expense and an income "Debt transfer" on Igor's debt. Rejected: Igor's 100 would count as earned and spent (income
   5100 instead of 5000, spending 245 instead of 145), and the two records can be changed apart.
3. A transfer between the two debts. Rejected by the owner as counterintuitive, and it is a second record.

| Question | Chosen | Rejected by the owner |
|---|---|---|
| Entering | my debt, then others' on top of it | the total in the split sheet, with "Me" as a row |
| Place in the form | the very bottom, in the place of "Split" | right under the account |
| Name | "Debt transfer" / «Перенос долга» | "I take it over" |

## What it records

Vadym paid 100 for me and 100 for Igor, category Food:

| | Effect |
|---|---|
| `Vadym` | −200 |
| `Igor` | +100 |
| Spending, Food | 100 |

The total is my part plus the others'. It is stored as any shared expense, so the database keeps its version.

## Entering

The last row of an expense's details is "Split" for an account and **"Debt transfer"** for a debt. It is one place with two
meanings, never two rows.

```
−100 zł
my debt

Account                          Vadym
0.00 zł → −200.00 zł after saving
…
Tags                           Add tag
Debt transfer               +100.00 zł
Igor 100
```

- Without anybody the row says "Add".
- The amount of the form is **my part** only. Once somebody is added, "my debt" stands under it *(my call)*, and the
  account's row counts with the total.
- A tap opens the sheet:

```
Debt transfer
Whose debt to Vadym you take over
( Search or new name                    )

Igor                    ( +100.00 zł ) [✓]
Anna                                   [ ]

My debt                        100.00 zł
Igor                          +100.00 zł
----------------------------------------
Vadym in total                 200.00 zł
[ Done ]
```

- It lists debts only, without the one that paid and without me. A new name creates a debt, as in the split sheet.
- Ticking a person puts in the same amount as mine; a tap on it opens the keypad with the calculator. There are no
  fractions or percents, since nothing is divided. While my part is 0, ticking opens the keypad at once. *(my call)*
- **The amounts don't depend on each other.** With mine changed from 100 to 120, Igor stays at 100 and Vadym's total is 220.
- **My part may be 0** when somebody is added. An old debt is taken over this way, without a purchase. A category is still
  asked for, though nothing is spent. *(my call for the last sentence)*
- Another currency works as in a split: the amount is in the currency of Vadym's debt, and what Igor's debt gets is
  converted and can be corrected.

### Changing who paid

*(my call)* The record stays the same, only its payer changes: 200 from the card with Igor's 100 becomes "my debt 100, Igor
+100" once Vadym is chosen, and 200 with an exact 100 for Igor on the way back. If the new payer is somebody whose debt was
added, that person's line is left out until another one pays, as today.

## Where it shows

As a shared expense does, with these words:

```
Party at my place                    −200.00 zł        all accounts
Food · Vadym                              12:57
 │ My share                            100.00
 │ Igor · debt transfer               +100.00

Party at my place                    +100.00 zł        only Igor
Debt transfer · Vadym                     12:57

Party at my place                    −200.00 zł        only Vadym
My share 100 · Igor                       12:57
```

- "Debt transfer" is written by the app, in its current language, and isn't stored. The owner's own words are the note.
- Without a note Igor's row is titled "Debt transfer", with "Vadym" under it. So is the whole record when my part is 0.
  *(my call for the last sentence)*

## Changing and deleting

- Editing opens the form with my part as the amount. Editing and deleting change both debts at once.
- **Deleting Igor's debt** makes the 100 mine, as for any share: Vadym is still owed 200. **Deleting Vadym's** deletes the
  record, Igor's 100 with it. Today's confirmations say both.
- **Duplicate / repeat last** copies the people; an archived one is left out, and my part stays as it was.
- An expense from a debt still can't be a purchase of an event. One that an event's split wrote has no "Debt transfer" row:
  the event would no longer agree with it. *(my call)*

## Nora

A chapter of its own, "Debt transfer", in the section about people, after "Split" *(my call for the place)*. Four steps, drawn
with the app's own components:

| Step | Shows |
|---|---|
| Your own debt | Vadym paid: an expense of 40, and he is the account |
| Somebody else's on top | the bottom row, a tick at Anna, the same 40 appears |
| What came out | Vadym is owed 80, Anna owes me 40, only my 40 are spent |
| Only somebody else's | my amount stays 0, only Anna's debt moves |

Every personality of Nora gets her remarks for it. The chapter about debts already ends with "Somebody paid for you"; it stays.

## Within the app's rules

- The sheet shares its rows, search, keypad and state with the sheets that divide a bill; what they have in common is not
  copied. The amounts are worked out in the domain, not in the sheet.
- Strings in English, Russian and Ukrainian, the last two written by meaning, with local humour for Nora.
- To update: `docs/requirements.md` §5.2 and §27, `docs/ui-design-system.md`, `docs/guide.md`, the rule in the split spec.

## Done when

- The example gives exactly the balances and the spending of the table, entered in the form as 100 and +100.
- Income doesn't change, and spending grows by my part only.
- 0 with Igor's 100 saves; 0 without anybody doesn't.
- Mine changed from 100 to 120 gives −220 for Vadym, and Igor keeps +100.
- An expense from a card is entered, shown and saved as before.
- The rows for all accounts, only Igor and only Vadym read as above, in three languages.
- Igor in another currency gets the amount the sheet showed.
- A new person typed in the sheet is created with the record or not at all.
- Every step of the chapter plays, and its words pass the guide's checks.
- The form, the sheet and the rows work at font scale 2.0 and on a 320x640 screen.

## Before building

Built on `feat/debt-transfer`, taken from `feat/server`, and merged back there: the owner wants it on that branch. `master` has
the Ukrainian translation (#151), which `feat/server` lacks, so it is merged in first.

## Left to the builder

How a debt that was added is told to the form's state, exact spacing and icons, the wording of all strings, Nora's pose.
