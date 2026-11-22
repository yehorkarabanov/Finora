# MoneyManager Import + Richer Default Categories Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A standalone `uv` Python script that converts a MoneyManager `.mmbackup` into a Finora v4 backup `.db`, plus a richer default category set in the app.

**Architecture:** App change first (new defaults + 3 icons), because the script mirrors that tree and a drift test reads `DefaultCategories.kt`. The script is a small package under `scripts/move-db/mm2finora/`: read source → pure transform (mapping tables + NBP rates) → write DB from the Room schema JSON → self-check → report. `convert.py` is the uv entry point.

**Tech Stack:** Kotlin/JUnit (app); Python ≥ 3.12 stdlib (`sqlite3`, `zipfile`, `urllib`, `decimal`, `zoneinfo`) + `tzdata`; pytest via `uv run --with`.

**Spec:** `docs/superpowers/specs/2026-11-22-moneymanager-import-design.md`

## Global Constraints

- Nothing from the converter ships in the app; no personal data in git (`scripts/move-db/.gitignore` ignores `*.mmbackup`, `out/`).
- Output matches `app/schemas/com.yehor.finora.data.db.FinoraDatabase/4.json`: entity/index `createSql`, `setupQueries`, `PRAGMA user_version = 4`, `journal_mode = DELETE`, `foreign_keys = ON`.
- Amounts are integer minor units; never floats. Rates are `Decimal` parsed from strings.
- Icons: Material Icons Extended 1.7.8, Rounded family only. New keys exactly: `fast_food` (`Icons.Rounded.Fastfood`), `hygiene` (`Icons.Rounded.Soap`), `language` (`Icons.Rounded.Translate`).
- Account colors and category colors are entries of `ui/common/ColorPalette.kt` only.
- All 20 MM accounts are imported (19 after merging `Cash in pockets(PLN)` + `Others(Cash in pockets)` into PLN "Cash in pockets"), all ACTIVE; every live transaction and transfer kept.
- Parents Privat(UAH) and every other non-merged account keep currency and amounts exactly.
- UAH→PLN conversion: NBP table A mid for the operation date, else latest earlier published date; `round-half-even(uah_minor × mid)`; exact PLN leg/real amount wins when present.
- `occurred_at` = date 12:00 Europe/Warsaw, +1 ms per item within the same date ordered by MM `created`.
- Test command (script): `uv run --with pytest --with tzdata pytest scripts/move-db/tests -q`

## Review Focus

1. NBP has no rate on the operation date (weekend, holiday, first days of the range) → use the latest earlier rate; the fetch window starts 14 days before the earliest date needed. (Task 3 test `test_weekend_uses_previous_business_day`, `test_window_starts_before_first_date`.)
2. NBP unreachable and no cache → script exits non-zero with a clear message and writes no `.db`. (Task 3 `test_fetch_failure_without_cache_raises`; Task 7 `test_cli_no_partial_output_on_failure`.)
3. A later backup brings a category or tag the tables don't know → conversion fails listing every unknown name, never silently files it under Other. (Task 5 `test_unknown_category_fails_loudly`.)
4. Rerunning over an existing `out/` → output replaced atomically, cache reused, same bytes-level content. (Task 7 `test_cli_rerun_is_deterministic`.)
5. A transaction whose native amount is missing or whose real currency differs from its account with no account amount → hard error naming the uid. (Task 2 `test_inconsistent_amount_fails`.)

---

### Task 1: New default categories and icons (app)

**Files:**
- Modify: `app/src/main/java/com/yehor/finora/domain/category/DefaultCategories.kt`
- Modify: `app/src/main/java/com/yehor/finora/designsystem/icon/IconCatalog.kt`, `.../icon/IconKeys.kt`
- Modify: `app/src/main/res/values/strings.xml`, `app/src/main/res/values-ru/strings.xml`
- Modify: `scripts/seed-db/generate-seed-db.mjs` (the `defaults` object, line ~52)
- Test: `app/src/test/java/com/yehor/finora/domain/category/DefaultCategoriesTest.kt`

**Interfaces:**
- Produces: `DefaultCategories.expense/income/transfer` with the tree below; Task 4 parses this file.

- [ ] **Step 1: Update `matchesTheSpecTable` to the new tree (failing test)**

```kotlin
assertEquals(listOf("Food","Housing","Transport","Phone & Internet","Shopping","Health","Personal Care",
    "Entertainment","Education","Travel","Gifts & Donations","Subscriptions","Fees & Charges","Other"),
    DefaultCategories.expense.map { it.name })
val kids = DefaultCategories.expense.associate { it.name to it.children.map { c -> c.name } }
assertEquals(listOf("Groceries","Restaurants & Cafes","Fast Food","Delivery"), kids["Food"])
assertEquals(listOf("Rent","Utilities","Maintenance"), kids["Housing"])
assertEquals(listOf("Public Transport","Taxi","Fuel","Parking"), kids["Transport"])
assertEquals(listOf("Mobile","Internet"), kids["Phone & Internet"])
assertEquals(listOf("Clothing","Electronics","Household"), kids["Shopping"])
assertEquals(listOf("Pharmacy","Doctor","Insurance"), kids["Health"])
assertEquals(listOf("Haircut","Hygiene"), kids["Personal Care"])
assertEquals(listOf("Games","Events","Sports & Fitness"), kids["Entertainment"])
assertEquals(listOf("Courses","Books"), kids["Education"])
assertEquals(listOf("Flights","Accommodation"), kids["Travel"])
assertEquals(listOf("Gifts","Charity"), kids["Gifts & Donations"])
assertEquals(listOf("Bank Fees","Taxes"), kids["Fees & Charges"])
assertEquals(listOf("Salary","Bonus","Freelance","Investment Income","Gifts","Refunds","Other"),
    DefaultCategories.income.map { it.name })
// transfer list unchanged
```

Also add `fun childrenUseParentColor()` asserting every child's `color == parent.color`.

- [ ] **Step 2: Run, expect FAIL**

Run: `./gradlew :app:testDebugUnitTest --tests "com.yehor.finora.domain.category.DefaultCategoriesTest"`
Expected: FAIL in `matchesTheSpecTable`.

- [ ] **Step 3: Add the 3 icons**

`IconCatalog`: `"fast_food" to IconEntry(Icons.Rounded.Fastfood, R.string.icon_fast_food)`, `"hygiene"` → `Icons.Rounded.Soap`, `"language"` → `Icons.Rounded.Translate`. `IconKeys.categoryGroups`: `fast_food` into the `food` group after `delivery`; `hygiene` into the group containing `haircut`; `language` into the group containing `courses`. Strings: en `Fast food` / `Hygiene` / `Language`; ru `Фастфуд` / `Гигиена` / `Язык`.

- [ ] **Step 4: Rewrite `DefaultCategories` with the tree and icons from the spec section "New default categories"**

Icon keys per spec (e.g. Fast Food `fast_food`, Household `furniture`, Events `tickets`, Phone & Internet `phone`). Colors: children = parent color; new top levels Phone & Internet INDIGO, Personal Care PINK, Education BLUE, Travel TEAL, Gifts & Donations PINK; Bonus GREEN. Update `generate-seed-db.mjs` `defaults` to the identical tree (it already supports `[name, icon, color, kids]`).

- [ ] **Step 5: Run the full unit suite, expect PASS**

Run: `./gradlew :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL (includes the icon catalog/keys sync test and `iconKeys ⊆ IconKeys.all`).

- [ ] **Step 6: Commit** — `feat: richer default categories with fast food, hygiene, language icons`

---

### Task 2: Script scaffold and MoneyManager reader

**Files:**
- Create: `scripts/move-db/convert.py` (PEP 723 header only + `main()` stub raising `SystemExit("not implemented")`)
- Create: `scripts/move-db/mm2finora/__init__.py`, `scripts/move-db/mm2finora/source.py`
- Create: `scripts/move-db/tests/conftest.py` (inserts `scripts/move-db` into `sys.path`), `scripts/move-db/tests/mmfixture.py`, `scripts/move-db/tests/test_source.py`

**Interfaces:**
- Produces (`source.py`), all `@dataclass(frozen=True)`:
  - `MmAccount(uid, title, icon, color: int, currency, removed: bool, position: int, created: str)`
  - `MmCategory(uid, title, type: str, removed: bool)` — type `"Income"|"Expense"`
  - `MmTag(uid, name, removed: bool)`
  - `MmTransaction(uid, type, amount_minor: int, currency, real_amount_minor: int|None, real_currency: str|None, date: datetime.date, created: str, modified: str, comment: str|None, account_uid, category_uid: str|None, tag_uids: tuple[str, ...])` — `amount_minor`/`currency` are in the account currency
  - `MmTransfer(uid, date, created, modified, comment, from_uid, from_amount: int, from_currency, to_uid, to_amount: int, to_currency)` — `to_*` filled from `from_*` when MM `toAmount` is null
  - `MmData(accounts, categories, tags, transactions, transfers, balances: dict[str, int])`
  - `open_backup(path: Path, workdir: Path) -> Path` (extracts `MyFinance.db`, returns its path)
  - `load(db_path: Path) -> MmData` (live rows only: `isRemoved=0` for transactions/transfers/links; accounts/categories/tags loaded with their `removed` flag; tag_uids in link order by `modified`)
  - `class SourceError(Exception)`
- Produces (`tests/mmfixture.py`): `make_mm_db(path, *, accounts, categories=(), tags=(), transactions=(), transfers=(), balances=None)` taking plain dicts with MM column names, and `make_mmbackup(db_path, out_path)` writing 8 bytes `b"\x08"*8` + ZIP(`MyFinance.db`, `backup_meta`).

- [ ] **Step 1: Write failing tests** in `test_source.py`:
  - `test_open_backup_skips_prefix` — fixture backup → `open_backup` returns a readable SQLite file.
  - `test_native_amount_prefers_account_amount` — row with `amountInAccountCurrency=52500, accountCurrencyCode=UAH, amountInRealCurrency=5000, realCurrencyCode=PLN` → `amount_minor == 52500`, `currency == "UAH"`, `real_amount_minor == 5000`, `real_currency == "PLN"`.
  - `test_native_amount_falls_back_to_real` — `amountInAccountCurrency NULL`, real 4900 PLN on a PLN account → `amount_minor == 4900`, `currency == "PLN"`.
  - `test_inconsistent_amount_fails` — account amount NULL and real currency USD on a PLN account → `SourceError` whose message contains the uid.
  - `test_removed_links_ignored_and_multi_tags_kept` — one tag link with `isRemoved=1`, two live → `tag_uids` has the two.
  - `test_transfer_same_currency_fills_to_amount` — `toAmount NULL` → `to_amount == from_amount`, `to_currency == from_currency`.
- [ ] **Step 2: Run, expect FAIL** (`ModuleNotFoundError: mm2finora.source`). Command: Global Constraints test command.
- [ ] **Step 3: Implement `source.py`** per the Interfaces block; `convert.py` header:

```python
# /// script
# requires-python = ">=3.12"
# dependencies = ["tzdata"]
# ///
```

- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** — `feat(move-db): read MoneyManager backups`

---

### Task 3: NBP UAH→PLN rates with cache

**Files:**
- Create: `scripts/move-db/mm2finora/rates.py`, `scripts/move-db/tests/test_rates.py`

**Interfaces:**
- Produces:
  - `class RateError(Exception)`
  - `class NbpRates:` `__init__(self, cache_path: Path, fetch: Callable[[str], dict] = http_get_json)`; `prepare(self, dates: Iterable[date]) -> None` (ensures cache covers `min(dates) - 14 days` … `max(dates)`, fetching missing spans in ≤ 93-day chunks from `https://api.nbp.pl/api/exchangerates/rates/a/uah/{start}/{end}/?format=json`, writing cache JSON `{"YYYY-MM-DD": "0.1234", ...}`); `rate_on(self, d: date) -> tuple[Decimal, date]` (mid on `d` or latest earlier date in cache; `RateError` if none).
  - `uah_to_pln(uah_minor: int, mid: Decimal) -> int` — `int((Decimal(uah_minor) * mid).quantize(Decimal(1), ROUND_HALF_EVEN))`.
  - `http_get_json(url: str) -> dict` (urllib, 30 s timeout, `Accept: application/json`, generic User-Agent `mm2finora`; HTTP 404 for a span with no data returns `{"rates": []}`).

- [ ] **Step 1: Failing tests** (fake `fetch` returning `{"rates":[{"effectiveDate":..., "mid":...}]}`):
  - `test_weekend_uses_previous_business_day` — cache has Fri 2024-09-06 `0.0934`; `rate_on(2024-09-08) == (Decimal("0.0934"), date(2024,9,6))`.
  - `test_window_starts_before_first_date` — `prepare([date(2025,1,1)])` → first fetched URL starts `2024-12-18`.
  - `test_chunks_at_most_93_days` — `prepare` over 200 days → every fetched span ≤ 93 days.
  - `test_cache_reused_offline` — second `NbpRates` on same cache with a `fetch` that raises → `rate_on` still works.
  - `test_fetch_failure_without_cache_raises` — `fetch` raises `OSError`, no cache → `RateError` mentioning "NBP".
  - `test_uah_to_pln_half_even` — `uah_to_pln(142344, Decimal("0.0995")) == 14163`; `uah_to_pln(5, Decimal("0.5")) == 2` (2.5 → 2).
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement `rates.py`.** Store mids as strings from the JSON (`str(mid)` of the parsed number is fine since NBP gives ≤ 4 decimals; parse with `json.loads(..., parse_float=Decimal)` to avoid float).
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** — `feat(move-db): NBP UAH rates with offline cache`

---

### Task 4: Mapping tables

**Files:**
- Create: `scripts/move-db/mm2finora/mapping.py`, `scripts/move-db/tests/test_mapping.py`

**Interfaces:**
- Produces:
  - `@dataclass(frozen=True) class CatDef(name: str, icon: str, color: int, children: tuple["CatDef", ...] = ())`
  - `DEFAULTS: dict[str, tuple[CatDef, ...]]` keys `"EXPENSE"|"INCOME"|"TRANSFER"` — identical to Task 1's tree.
  - `EXTENSIONS: dict[tuple[str, str], tuple[CatDef, ...]]` — `(type, parent name)` → extra children; top-level income extension under key `("INCOME", "")`. Values per spec "Yehor's extensions": Education › Language Courses (`language`), Tuition (`school`); Health › Dental (`doctor`), Massage (`beauty`); Entertainment › Leisure (`events`); Fees & Charges › Documents (`fees`); income Scholarship (`school`, GREEN).
  - `CATEGORY_RULES: tuple[tuple[str, str, str | None, str], ...]` — `(mm_type, mm_category_title, mm_tag_name | None, finora_path)`; path is `"Food/Groceries"` style, in the spec table's row order, tag rows before their plain row. Includes every row of the spec mapping table (Другое maps for both expense uids by title).
  - `TAG_RENAMES: dict[str, str]` — MM tag name → Finora name, from spec "Tags" (merges are many→one).
  - `ACCOUNT_KIND: dict[str, tuple[str, str]]` — MM icon → (Finora type, icon key): `bank→(BANK,bank)`, `cash→(CASH,cash)`, `purse→(CASH,wallet)`, `piggy_bank→(SAVINGS,savings)`, `investments→(INVESTMENT,investments)`.
  - `MERGED_UIDS = frozenset({"60f7c555-c91c-4bb8-acb7-155c2fe72185", "e0ceab9f-96ff-49de-8aae-e82768a3f3a2"})`, `MERGED_ACCOUNT = ("Cash in pockets", "PLN", "CASH", "wallet")`.
  - `PALETTE: tuple[int, ...]` — the 28 colors of `ColorPalette.kt` in file order.
  - `nearest_palette_color(argb: int) -> int` — min CIELAB ΔE76 (sRGB D65), ties → earlier palette entry.
  - `TRANSFER_EXCHANGE = "Currency Exchange"`, `TRANSFER_INVEST = "Investment Deposit"`, `TRANSFER_OWN = "Own Account Transfer"`.

- [ ] **Step 1: Failing tests:**
  - `test_defaults_match_kotlin` — parse `app/src/main/java/com/yehor/finora/domain/category/DefaultCategories.kt` with `re.findall(r'DefaultCategory\(\s*"([^"]+)",\s*"([^"]+)"', text)` → list of (name, icon) equals DFS walk of `DEFAULTS` in EXPENSE, INCOME, TRANSFER order.
  - `test_palette_matches_kotlin` — `re.findall(r"0xFF([0-9A-F]{6})L, //", ColorPalette.kt)` → equals `PALETTE` (as `0xFF......`).
  - `test_nearest_palette_exact_and_near` — each palette color maps to itself; `nearest_palette_color(4280431826)` (MM My Erste(PLN)) returns a member of `PALETTE`; `nearest_palette_color(0xFFDD2828) == 0xFFDC2626`.
  - `test_every_rule_path_exists` — every `finora_path` resolves in DEFAULTS+EXTENSIONS for its type.
  - `test_extension_icons_exist` — every icon in DEFAULTS+EXTENSIONS is in the key list of `IconKeys.kt` (`re.findall(r'"([a-z_]+)"', ...)`).
  - `test_tag_merges` — `TAG_RENAMES["Общага"] == TAG_RENAMES["Dormitory"] == "Dormitory"`; `врач`, `врачи`, `Doctor` → `Doctor`; `temu`, `Temu` → `Temu`; `Бедронка` → `Biedronka`; `Жабка` → `Żabka`.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement `mapping.py`.**
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** — `feat(move-db): category, tag, account and color mapping`

---

### Task 5: Transform

**Files:**
- Create: `scripts/move-db/mm2finora/transform.py`, `scripts/move-db/tests/test_transform.py`

**Interfaces:**
- Consumes: `MmData` (Task 2), `NbpRates.rate_on`, `uah_to_pln` (Task 3), everything in `mapping.py` (Task 4).
- Produces:
  - `FAccount(key, name, currency, type, icon, color, created_at: int)`; key = MM uid, or `"cash-in-pockets"` for the merge (`created_at` = earliest of the two).
  - `FCategory(key, name, type, icon, color, parent_key: str | None)`; key = `"TYPE:Parent"` or `"TYPE:Parent/Child"`.
  - `FEntry(account_key, currency, amount_minor: int)`
  - `FOperation(type, occurred_at: int, category_key: str | None, description: str | None, created_at: int, updated_at: int, entries: tuple[FEntry, ...], tags: tuple[str, ...], source_uid: str)`
  - `Conversion(source_uid, date, uah_minor, mid: Decimal | None, rate_date: date | None, pln_minor, how: str)` — `how ∈ {"nbp", "exact-real", "exact-transfer-leg"}`
  - `TransformResult(accounts, categories, tags: tuple[str, ...], operations, conversions, conflicts: list[str], category_counts: dict[str, int])`
  - `conversion_dates(mm: MmData) -> set[date]` — dates of merged-account items that will need NBP (so the CLI can `prepare` rates first).
  - `transform(mm: MmData, rates) -> TransformResult`
  - `class MappingError(Exception)` listing all unknown categories/tags at once.

Rules (from spec; the ones a test pins are listed in Step 1):
- Categories output = DEFAULTS + EXTENSIONS, parents before children, all created (even unused).
- Transaction category: rules for its `(type, category title)`; among tag rules whose tag is on the transaction take the first in rule order; if a second tag rule with a different path also matches, append a conflict line; else the plain row. No MM category → `None`.
- Tags: every live tag on a transaction, renamed via `TAG_RENAMES`, de-duplicated per operation; output tag set = used names only.
- Merged account items: transaction with `real_currency == "PLN"` → PLN = `real_amount_minor` (`exact-real`); transfer whose other leg is PLN → that leg's amount (`exact-transfer-leg`); otherwise NBP. Description gets ` [orig {uah:.2f} UAH @ NBP {mid} {rate_date}]` (or ` [orig … UAH]` for exact cases).
- Transfer category: destination account MM icon `investments` → Investment Deposit; else currencies differ → Currency Exchange; else Own Account Transfer. A transfer whose two legs map to the same Finora account → `MappingError`.
- `occurred_at`: all items (transactions + transfers) grouped by date, sorted by (`created`, `uid`), ms = Warsaw-noon epoch ms + index.
- Description: comment stripped, empty → None, then note appended.

- [ ] **Step 1: Failing tests** (build `MmData` directly, fake rates object with `rate_on` returning `(Decimal("0.1"), d)`):
  - `test_tag_rule_beats_plain_row` — Продукты + Бедронка → `"EXPENSE:Food/Groceries"`, tags `("Biedronka",)`; Кафе + Фастфуд → `Food/Fast Food`; Дом + Общага → `Housing/Rent`, tag `"Dormitory"`.
  - `test_multi_tag_conflict_reported` — Здоровье + Лекарства + Doctor → `Health/Pharmacy`, `len(conflicts) == 1`.
  - `test_games_keep_steam_and_debt` — Games computer + Steam + Debt → `Entertainment/Games`, tags `{"Steam","Debt"}`.
  - `test_unknown_category_fails_loudly` — two unknown titles → one `MappingError` naming both.
  - `test_merged_account_nbp` — Expense 142344 UAH on `60f7c555…` → entry `("cash-in-pockets","PLN",-14234)`, conversion `how == "nbp"`, description contains `"1423.44 UAH"`.
  - `test_merged_account_exact_real` — the 525 UAH / 50 PLN row → `-5000` PLN, `how == "exact-real"`.
  - `test_merged_transfer_uses_pln_leg` — Parents Cash(PLN) 10000 → Others 105000 UAH → entries `-10000` and `+10000`, both PLN.
  - `test_unchanged_accounts_exact` — Parents Privat UAH expense 80634 → `-80634` UAH, no conversion.
  - `test_all_accounts_imported_active` — 3 accounts incl. one `removed=True` with no operations → 3 `FAccount`; merged pair → one.
  - `test_transfer_categories` — PLN→USD to an `investments` account → Investment Deposit; USD→PLN → Currency Exchange; USD→USD → Own Account Transfer.
  - `test_same_day_order` — two items on one date, created 10:00 and 09:00 → the 09:00 one has the smaller `occurred_at`, difference 1; base equals `2024-09-06T12:00+02:00` epoch ms.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement `transform.py`.**
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** — `feat(move-db): transform MoneyManager data to Finora model`

---

### Task 6: Writer and self-checks

**Files:**
- Create: `scripts/move-db/mm2finora/writer.py`, `scripts/move-db/mm2finora/checks.py`, `scripts/move-db/tests/test_writer_checks.py`

**Interfaces:**
- Consumes: `TransformResult` (Task 5), `MmData` (Task 2), `MERGED_UIDS` (Task 4).
- Produces:
  - `write_finora_db(result: TransformResult, repo_root: Path, out_path: Path) -> None` — writes to `out_path.with_suffix(".tmp")` then `os.replace`; creates schema from `4.json` as `scripts/seed-db/generate-seed-db.mjs` does; inserts currencies parsed from `CurrencyRegistry.kt` with regex `Entry\("([A-Z]{3})", (\d), "([^"]*)", "([^"]*)"\)` (fail if < 100); accounts (status `ACTIVE`, description NULL), categories, tags (color NULL, created_at = run start), operations, ledger entries (`occurred_at` copied from the operation), operation_tag.
  - `verify(out_path: Path, mm: MmData, result: TransformResult) -> list[str]` — empty means OK. Checks: operation count = `len(mm.transactions) + len(mm.transfers)`; for each MM account not in `MERGED_UIDS`, Σ ledger amount = `mm.balances[uid]` (missing balance → 0); `PRAGMA foreign_key_check` empty; every SQL in `InvariantChecker.kt` (port all of them verbatim into `checks.INVARIANTS: list[tuple[str, str]]`) returns no rows; `PRAGMA user_version == 4`.

- [ ] **Step 1: Failing tests** (small `TransformResult` from Task 5 helpers on fixture data):
  - `test_written_db_has_room_identity` — `room_master_table` identity hash equals `KnownSchemas` v4 `"ac53589c37c83623dc57104706da2af7"`; `user_version == 4`.
  - `test_verify_passes_on_good_db` — `verify(...) == []`.
  - `test_verify_catches_balance_mismatch` — tamper one `amount_minor` → message names the account title.
  - `test_verify_catches_invariant` — insert an INCOME with a negative entry → message contains `"income entry not positive"`.
  - `test_write_is_atomic` — make `write_finora_db` fail midway (monkeypatch insert to raise) with an existing `out_path` → old file unchanged, no `.tmp` left.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement `writer.py` and `checks.py`.**
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Commit** — `feat(move-db): write Finora v4 backup and verify it`

---

### Task 7: Report, CLI, and the real run

**Files:**
- Create: `scripts/move-db/mm2finora/report.py`, `scripts/move-db/tests/test_cli.py`, `scripts/move-db/README.md`
- Modify: `scripts/move-db/convert.py`

**Interfaces:**
- Consumes: all previous tasks.
- Produces:
  - `render_report(mm: MmData, result: TransformResult, out_db: Path) -> str` — Markdown with: totals; Finora category → count; tag renames/merges with counts; MM account → Finora account (name, currency, type, palette color hex); every `Conversion` row (date, UAH, how, mid, rate date, PLN) and Cash in pockets final PLN balance; conflicts; MM removed accounts imported as active.
  - `main(argv: list[str] | None = None) -> int` in `convert.py`: `convert.py [BACKUP] [--out DIR]`; default BACKUP = the single `*.mmbackup` next to the script (error if 0 or >1); default DIR = `scripts/move-db/out`. Flow: `open_backup` → `load` → `NbpRates(DIR/"nbp-uah.json").prepare(conversion_dates(mm))` → `transform` → `write_finora_db(DIR/"Finora-import.db")` → `verify` (on failure delete the db, print problems, return 1) → write `DIR/report.md` → print summary. `RateError`/`MappingError`/`SourceError` → message to stderr, return 1, no db.

- [ ] **Step 1: Failing tests:**
  - `test_cli_end_to_end_fixture` — fixture `.mmbackup` + pre-seeded rate cache → exit 0, `Finora-import.db` and `report.md` exist, report contains `"Cash in pockets"`.
  - `test_cli_no_partial_output_on_failure` — fixture with an unknown category → exit 1, no `Finora-import.db`.
  - `test_cli_rerun_is_deterministic` — run twice; `SELECT * FROM operation ORDER BY id` and `ledger_entry` identical both runs.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement `report.py` and `convert.py` `main`; README: one paragraph + the run command + "import via Settings › Data › Import".**
- [ ] **Step 4: Run the suite, expect PASS.**
- [ ] **Step 5: Real run**

Run: `uv run scripts/move-db/convert.py`
Expected: exit 0; summary shows 1625 transactions + 39 transfers, 19 accounts, verify OK. Open `scripts/move-db/out/report.md` and check: no unexpected conflicts, Cash in pockets PLN balance plausible, every MM category accounted for. `git status` shows no files under `scripts/move-db/out/`.

- [ ] **Step 6: Commit** — `feat(move-db): CLI, report and README` (never add `out/` or the backup).
