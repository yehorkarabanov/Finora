# Default category translation via `seed_key` — design

Date: 2026-11-24 · Branch: feat/1.2 · Issues: #32 / #38

## Intent

Seeded default categories must show in the app language and follow language switches, while any
category the user renamed keeps the user's text. The first implementation (uncommitted on feat/1.2,
`DefaultCategoryNames`) identifies a default by its stored English name. That causes:

- user-created or imported categories named "Taxi", "Other", … get translated;
- renaming "Еда" back to "Food" is impossible (it is shown as "Еда" again);
- a user's own "Еда" and the default "Food" look identical;
- editing a seed name or a map key silently breaks translation.

Fix: give seeded rows a stable identity, a `seed_key` column.

## Goals / non-goals

- Goals: translate by key, not by text; existing installs and old backups keep translation;
  renaming clears the key; no change to how names are stored (English stays in `name`).
- Non-goals: translating user categories; translating tags/accounts; changing the seed set.
- Anti-goals: losing or rewriting user names; destructive migration.

## Approaches

1. Keep text matching, narrow it (e.g. only known seed ids). No migration, identity stays implicit.
2. **`seed_key` column (picked).** Standard pattern, fixes all four problems, needs a v4→v5 migration.
3. Translate once at seed time. Simplest, but names never follow a language switch — rejected.

## Design

- **Schema v5:** `category.seed_key TEXT NULL` (`CategoryEntity.seedKey`). `FinoraDatabase.VERSION = 5`,
  export `schemas/.../5.json`.
- **Keys:** `DefaultCategory` gets a `key: String` (stable, snake_case, unique across the whole seed,
  e.g. `food`, `groceries`, `gifts_donations`, `gifts`). Keys match the `default_category_<key>`
  string resource names. A unit test asserts keys are unique and every key has a string resource.
- **Seed:** `DefaultCategorySeedCallback` writes `seed_key` for every row.
- **`MIGRATION_4_5` (manual, added to `ALL_MIGRATIONS`):** `ALTER TABLE category ADD COLUMN seed_key TEXT`,
  then backfill from `DefaultCategories`: set the key on a row whose `name` and `type` equal the seed
  entry and whose parent matches the seed structure (top-level ⇔ `parent_id IS NULL`; child ⇔ parent's
  name is the seed parent's name). At most one row per key (lowest `id`). Because `BackupImporter`
  upgrades older backups through the same chain, old backups get keys too.
- **Display (`DefaultCategoryNames`):** map becomes `key → @StringRes`. `display(name, seedKey, lang)`
  returns the localized string when `seedKey` is known, otherwise `name`. The English-name map is removed.
  Language flow / config-change handling stays as is.
- **Rename (`CategoryRepository.update`):** if the new name equals the current display name → keep stored
  `name` and `seed_key` (only icon/color changed). Otherwise → store the new name and set `seed_key = NULL`.
  DAO `updateDetails` gains a `seedKey` parameter (or a separate `clearSeedKey`).
- **Backup preview (`BackupImporter`):** the display lambda takes `(name, seedKey)`; the preview query reads
  `seed_key`.
- **Other imports (MoneyManager), user-created categories:** `seed_key = NULL`, never translated.
- **CSV export:** unchanged — it uses the repository tree, so it exports display names.

## Tests

- `MigrationTestHelper` test 4→5: seeded names get keys, renamed/user rows stay NULL, duplicates get one key.
- `DefaultCategoryNamesTest` / `CategoryRepositoryTest`: translate by key; user "Taxi" not translated;
  rename clears key; icon-only edit keeps key; rename to the English name stays as typed.
- Key uniqueness + string resource existence (en and ru).

## Left to the builder

DAO method shape, exact backfill SQL, test helper updates (`TestCategoryNames`).
