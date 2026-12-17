@docs/superpowers/specs/2026-11-11-ci-lint-hooks-design.md 

backup password: #13
backup to Google Drive: #14

performance leftovers: @docs/performance/overview.md

1. baseline profile (cold start, first visits)
2. account/tag filters: correlated `EXISTS` -> `IN (SELECT ...)`, measure with `IndexAuditTest`

try https://github.com/emilkowalski/skills

[ksp] app/src/main/java/com/yehor/finora/data/db/Entities.kt:155 (still reported on master, 2026-12-17):
(account_id,currency_code) column (s) reference a foreign key but they are not part of an index.
This may trigger full table scans whenever parent table is modified so you are highly advised to
create an index that covers these columns.