multi currency sorting for transactions page

@docs/superpowers/specs/2026-11-11-ci-lint-hooks-design.md 

add optional password for data backup
add backup to google drive

performance leftovers: @docs/performance/overview.md

1. baseline profile (cold start, first visits)

try https://github.com/emilkowalski/skills

in transaction amount input I cannot change number in the middle, maybe lets use the default android
number only keyboard

in transaction details preview if something changed add confirmation to clear when swipe down

in recuring all money display should follow the app design and components (aka, cents should be a
bit smaller)

in account add ability to change places and store this in db

in statistics, remove No tag (income/ outcome)

navigation though screens using gestures

design-system cleanup (doc sync, M3 leftovers, shared dialog/divider/empty state):
@docs/design-system-audit.md

[ksp] /home/runner/work/Finora/Finora/app/src/main/java/com/yehor/***/data/db/Entities.kt:150:
(account_id,currency_code) column (s) reference a foreign key but they are not part of an index.
This may trigger full table scans whenever parent table is modified so you are highly advised to
create an index that covers these columns.