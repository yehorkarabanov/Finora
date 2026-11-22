# move-db

Standalone script that converts a personal MoneyManager `.mmbackup` into a Finora backup database
(`Finora-import.db`) plus a `report.md` describing the mapping. UAH amounts in the merged "Cash in
pockets" account are converted to PLN using NBP mid rates (cached in `out/nbp-uah.json`).

Put the single `.mmbackup` next to `convert.py`, then run from the repo root:

    uv run scripts/move-db/convert.py [BACKUP] [--out DIR]

Import the result in the app via Settings > Data > Import. The backup and `out/` are git-ignored.
