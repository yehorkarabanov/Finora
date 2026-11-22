# MoneyManager → Finora import, and richer default categories

Date: 2026-11-22 · Branch: `feat/import-moneymanager`

## Intent

Yehor is moving his own history (2023-07 → 2026-11) from the MoneyManager Android app into Finora.
The migration is a one-off for his data, so it is a standalone script, not an app feature. While
mapping his categories it became clear Finora's seeded defaults are thin (20 rows), so the second
part enriches the defaults for every new install, shaped so his own structure *extends* them.

Two deliverables:

1. **Converter** — `scripts/move-db/convert.py`, a `uv` single-file Python script. Reads a
   `.mmbackup`, writes a Finora backup `.db` (current schema, v4) restorable through
   Settings › Data › Import, plus a human-readable report.
2. **Defaults** — new `DefaultCategories` set in the app (plus the 3 icons it needs).

## Goals / non-goals / anti-goals

- Goal: every live transaction and transfer lands in Finora with the correct amount, currency,
  date, account, comment, category and tags; every account balance matches MoneyManager (except the
  one account whose currency deliberately changes, below).
- Goal: categories become a two-level English tree; tags become English, de-duplicated.
- Goal: defaults useful to most users, not tailored to Yehor.
- Non-goal: in-app MoneyManager import; recurring payments (source has none); budgets/limits.
- Anti-goal: shipping any converter code or personal data in the app or in git.
- Anti-goal: "correcting" amounts the bank actually charged. UAH-card purchases in Polish shops stay
  in UAH as recorded — each bank's own rate makes a recomputation less precise than the record.

## Source format (verified)

`.mmbackup` = 8 junk bytes + ZIP with `MyFinance.db` (SQLite) and `backup_meta`. Read the ZIP by
seeking to the first `PK\x03\x04` (Python's `zipfile` tolerates the prefix).

- `account`, `category`, `tag`, `transaction`, `transfer`; all have `isRemoved`.
- Links in `sync_link(entityType, entityUid, otherType, otherUid, isRemoved)`:
  Transaction→Account / Category / Tag (a transaction may have several tags), Transfer→FromAccount /
  ToAccount. Ignore links with `isRemoved=1`.
- Amounts are integer minor units (×100). Transaction native amount =
  `amountInAccountCurrency` when not null, else `amountInRealCurrency` (then `realCurrencyCode` equals
  the account currency). `amountInDefaultCurrency` is the UAH display value — ignore it.
  The 3 rows with both fields set (PLN real, UAH account) use `amountInAccountCurrency` (UAH).
- `type` ∈ Income / Expense; amounts are positive, sign comes from type.
- Transfer: `fromAmount`/`fromCurrencyCode`; `toAmount` null ⇒ same currency, to-amount = fromAmount.
- `date` is `YYYY-MM-DD` with no time; `created` is a UTC ISO timestamp.
- `account_balance.value` = current balance; verified equal to Σ(income − expense ± transfers) for
  all 20 accounts. Use it as the check oracle.

Live data: 1625 transactions, 39 transfers, 17 live accounts, 31 categories, 40 tags.

## Accounts

Import all non-removed accounts with their names (already English), Finora `type` and icon key from
the MM icon: `bank`→BANK/`bank`, `cash`→CASH/`cash`, `purse`→CASH/`wallet`,
`piggy_bank`→SAVINGS/`savings`, `investments`→INVESTMENT/`investments`.

- **Color:** never copy the MM value. Map it to the perceptually nearest entry of
  `ui/common/ColorPalette.kt` (CIELAB ΔE2000 or ΔE76 on the sRGB values; the script keeps its
  own copy of the palette list).
- **Status:** every account is ACTIVE; nothing is archived.
- **All 20 MM accounts are imported** (19 after the Cash in pockets merge), including the ones MM
  marked removed (Investment(USD), Investment(PLN), Santander(USD), Cash(PLN), Cash(USD), the UAH
  "My Erste(EUR)"), as ordinary ACTIVE accounts with their currency and every live transaction and
  transfer, exactly as they are. All cross-account transfers are kept.

**Merge into one PLN account "Cash in pockets":** MM `Cash in pockets(PLN)` (UAH) and
`Others(Cash in pockets)` (UAH). Every one of their transactions and transfer legs is converted
UAH → PLN:

- If the other leg of a transfer is already PLN, use that exact PLN amount (e.g. 100 PLN cash →
  1050 UAH becomes 100 PLN → 100 PLN). A PLN→PLN transfer between `Parents Cash(PLN)` and Cash in
  pockets is still a valid transfer (two different accounts).
- Otherwise convert with the NBP mid rate for UAH (table A) on the operation date; for a weekend or
  holiday use the latest published rate before that date. PLN amount = round-half-even(UAH × rate) to
  2 decimals.
- Rates are fetched from `https://api.nbp.pl/api/exchangerates/rates/a/uah/{start}/{end}/?format=json`
  (max 93 days per request) and cached in `scripts/move-db/out/nbp-uah.json`, so reruns are offline.
- Append the original to the description: `[orig 1 423.44 UAH @ NBP 0.0998 2026-11-10]` (exact form
  is the builder's call; it must contain the UAH amount, rate and rate date).

Every other account keeps its currency and amounts exactly. Parents Privat(UAH) stays UAH.

## Operations

- Transaction → `operation` (INCOME/EXPENSE) + one `ledger_entry` (+ for income, − for expense).
- Transfer → `operation` TRANSFER + two entries (−from, +to) on two distinct accounts.
- `occurred_at`: the date at 12:00 in Europe/Warsaw → epoch ms. Same-day order: by MM `created`,
  adding +1 ms per item so the in-day order is stable (same rule both entries share).
- `created_at`/`updated_at`: MM `created`/`modified`.
- `description`: MM `comment` (trimmed, empty → NULL) + the conversion note above if any.
- No opening balances: MM had none; balances come from operations alone.
- 43 transactions have no category → `category_id` NULL (allowed).
- Transfer category: the two currencies differ → *Currency Exchange*; destination is an Investment
  account → *Investment Deposit*; otherwise *Own Account Transfer*.

## Categories

The output DB contains the **new default tree** (below) plus Yehor's extensions, built by the script
from the same definition as `DefaultCategories.kt` (the script holds its own copy, like
`scripts/seed-db` does). Mapping, MM category [+ tag] → Finora:

| MM | Finora |
|---|---|
| Продукты | Food › Groceries |
| Кафе | Food › Restaurants & Cafes |
| Кафе + Фастфуд / Макдональдс / Бургер Кинг | Food › Fast Food |
| Кафе + Food delivery | Food › Delivery |
| Дом | Housing |
| Дом + Rent / Общага / Dormitory | Housing › Rent |
| Дом + Electricity | Housing › Utilities |
| Транспорт | Transport |
| Транспорт + Автобус | Transport › Public Transport |
| Транспорт + Taxi | Transport › Taxi |
| Путешествие | Travel |
| Телефон | Phone & Internet › Mobile |
| Телефон + MediaExpert | Shopping › Electronics |
| Интернет | Phone & Internet › Internet |
| Образование | Education |
| Образование + Polish | Education › Language Courses *(ext)* |
| Образование + University | Education › Tuition *(ext)* |
| Здоровье | Health |
| Здоровье + Лекарства | Health › Pharmacy |
| Здоровье + Doctor / врач / врачи / анализы / nfz | Health › Doctor |
| Здоровье + Stomatology | Health › Dental *(ext)* |
| Здоровье + Massage | Health › Massage *(ext)* |
| Стрижка | Personal Care › Haircut |
| Гигиена | Personal Care › Hygiene |
| Одежда | Shopping › Clothing |
| Компьютер | Shopping › Electronics |
| Товары для дома | Shopping › Household |
| Games computer, Компьютерные игры | Entertainment › Games |
| Спорт | Entertainment › Sports & Fitness |
| Досуг | Entertainment › Leisure *(ext)* |
| Подарки | Gifts & Donations › Gifts |
| Ai | Subscriptions |
| Документы | Fees & Charges › Documents *(ext)* |
| Другое (both expense rows) | Other (expense) |
| Зарплата | Salary |
| Стипендия | Scholarship *(ext, income)* |
| Возврат товара, Не моя часть покупки | Refunds |
| Подарок | Gifts (income) |
| Другое (income) | Other (income) |

Rule order: a (category, tag) row beats the plain-category row. If a transaction has several tags
that each give a subcategory, take the first match in the table's order and list the conflict in the
report. Categories with zero live transactions (Семья, Проценты по вкладу) are not created as
extensions — the defaults already cover them.

## Tags

Every tag stays on its transactions, including ones that also drove a subcategory (so filtering by
"Rent" or "Steam" still works). English names; duplicates merged:

Бедронка→Biedronka, Жабка→Żabka, Фастфуд→Fast Food, Автобус→Bus, Киевстар→Kyivstar,
Лекарства→Medicine, Макдональдс→McDonald's, Бургер Кинг→Burger King, Пепко→Pepco,
спортзал→Gym, Rossman→Rossmann, allegro→Allegro, анализы→Lab Tests, Аренда велосипеда→Bike Rental,
nfz→NFZ, beer→Beer, Общага + Dormitory→Dormitory, врач + врачи + Doctor→Doctor, temu + Temu→Temu.
Others keep their name (Polish, Debt, Play (phone)→Play, Auchan, Aldi, Rent, Taxi, Steam, Massage,
IBM, Train, MediaExpert, Electricity, University, Stomatology, Food delivery, Restaurant).
Removed tags are imported only if a live transaction still links them.

## New default categories (app change)

Material Icons Extended 1.7.8, Rounded family only. Three new icon keys, verified present in
`material-icons-extended-android-1.7.8` under `rounded/`: `fast_food` (Fastfood), `hygiene` (Soap),
`language` (Translate). Each needs an `IconCatalog` entry, `IconKeys` entry and `icon_*` string.

Expense (italic = new):
- Food: Groceries, Restaurants & Cafes, *Fast Food* (fast_food), *Delivery* (delivery)
- Housing: *Rent* (rent), *Utilities* (utilities), *Maintenance* (repairs)
- Transport: *Public Transport* (bus), *Taxi* (taxi), *Fuel* (fuel), *Parking* (parking)
- *Phone & Internet* (phone): *Mobile* (phone), *Internet* (internet)
- Shopping: *Clothing* (clothing), *Electronics* (electronics), *Household* (furniture)
- Health: *Pharmacy* (pharmacy), *Doctor* (doctor), *Insurance* (insurance)
- *Personal Care* (beauty): *Haircut* (haircut), *Hygiene* (hygiene)
- Entertainment: *Games* (games), *Events* (tickets), *Sports & Fitness* (fitness)
- *Education* (school): *Courses* (courses), *Books* (books)
- *Travel* (travel): *Flights* (flight), *Accommodation* (hotel)
- *Gifts & Donations* (gift): *Gifts* (gift), *Charity* (charity)
- Subscriptions; Fees & Charges: *Bank Fees* (fees), *Taxes* (taxes); Other

Income: Salary, *Bonus* (bonus), Freelance, Investment Income, Gifts, Refunds, Other.
Transfer: unchanged.

Yehor's extensions (script only): Education › Language Courses (language), Tuition (school);
Health › Dental (doctor), Massage (beauty); Entertainment › Leisure (events);
Fees & Charges › Documents (fees); Income › Scholarship (school).

Colors: children take the parent's palette color (existing convention). New top levels:
Phone & Internet INDIGO, Personal Care PINK, Education BLUE, Travel TEAL, Gifts & Donations PINK.

Only new installs get the new defaults (seeded at DB creation); existing installs are untouched.
Update `DefaultCategories.kt`, `DefaultCategoriesTest`, `DefaultCategorySeedTest` if counts are
asserted, and the copy inside `scripts/seed-db/generate-seed-db.mjs`.

## Output and verification

- `uv run scripts/move-db/convert.py <backup.mmbackup> [--out scripts/move-db/out/]` →
  `Finora-import.db` + `report.md`. Default input: the single `*.mmbackup` in `scripts/move-db/`.
- Build the DB from `app/schemas/.../FinoraDatabase/4.json` exactly like the seed script: entity and
  index `createSql`, `setupQueries` (room_master_table + identity hash), `PRAGMA user_version = 4`,
  journal mode DELETE, currencies parsed from `CurrencyRegistry.kt`, `foreign_keys=ON`.
- Self-checks before writing success (script exits non-zero on any failure):
  - counts: imported transactions + transfers = live MM counts;
  - per account (unchanged currency) balance = MM `account_balance` to the minor unit;
  - `PRAGMA foreign_key_check` empty;
  - the InvariantChecker SQL (ported to Python) returns no rows.
- Report: mapping table with counts per Finora category, tag renames/merges, every converted
  Cash-in-pockets row (date, UAH, rate, PLN), its final PLN balance, multi-tag conflicts, skipped rows.
- `scripts/move-db/.gitignore` already ignores `*.mmbackup` and `out/`; only `convert.py` (and
  optionally a README section) is committed.

## Approaches considered

- **Standalone uv Python script → Finora backup .db (chosen).** Same pattern as `scripts/seed-db`,
  uses the app's existing import path and its validation, nothing ships in the app.
- In-app MoneyManager importer — rejected: permanent app code for a one-time personal migration.
- Convert to Finora CSV — rejected: Finora restores from `.db`; CSV would lose account types/tags.

## Left to the builder

Exact description-note format; tie-breaking details inside the same day; report layout.
