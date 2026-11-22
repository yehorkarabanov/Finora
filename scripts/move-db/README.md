# move-db

Standalone script that converts a personal MoneyManager `.mmbackup` into a Finora backup database
(`Finora-import.db`) plus a `report.md` describing the mapping. UAH amounts in the merged "Cash in
pockets" account are converted to PLN using NBP mid rates (cached in `out/nbp-uah.json`).

Put the single `.mmbackup` next to `convert.py`, then run from the repo root:

    uv run scripts/move-db/convert.py [BACKUP] [--out DIR]

Import the result in the app via Settings > Data > Import. The backup and `out/` are git-ignored.

## Accounts

Names lose their `(XXX)` currency suffix ("My Erste (PLN)" becomes "My Erste"); the currency is a
separate field. Empty MoneyManager leftovers listed in `mapping.DROPPED_UIDS` (Cash (PLN), Cash
(USD),
a second My Erste (EUR)) are not imported, and the script fails if one of them gains a row.
`mapping.ACCOUNT_ALIASES` folds Privat My (UAH) into My Privat (UAH).

## Transfer categories

Each MoneyManager transfer becomes one Finora TRANSFER operation. Its category is chosen in this
order: if the destination account is an investment account, "Investment Deposit"; otherwise, if the
two currencies differ, "Currency Exchange"; otherwise "Own Account Transfer".

## Skipped rows

Rows MoneyManager marked as deleted (`isRemoved=1`) are not imported; the report lists how many
transactions and how many transfers were skipped.

Uncategorized expenses on investment accounts are also skipped. In MoneyManager they only zeroed
the balance, so in Finora the money stays in the Investment account. The report lists them.
