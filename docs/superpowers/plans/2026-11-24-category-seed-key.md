# Category `seed_key` Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Translate seeded default categories by a stable `seed_key` column instead of by their stored English name.

**Architecture:** Each `DefaultCategory` gets a unique `key`; the seed and a new manual `MIGRATION_4_5` write it to `category.seed_key`. `DefaultCategoryNames` maps key → `@StringRes`; `CategoryRepository` displays by key and clears the key on a real rename. Backup preview reads `seed_key` too.

**Tech Stack:** Kotlin, Room (manual migrations, exported schemas, `MigrationTestHelper`), Hilt, JUnit4 (JVM unit tests + instrumented tests on the connected emulator).

**Spec:** `docs/superpowers/specs/2026-11-24-category-seed-key-design.md`

## Global Constraints

- Schema v5: `category.seed_key TEXT NULL` (`CategoryEntity.seedKey`). `FinoraDatabase.VERSION = 5`, export `app/schemas/com.yehor.finora.data.db.FinoraDatabase/5.json` and commit it.
- `MIGRATION_4_5` is manual and added to `ALL_MIGRATIONS`. Never `fallbackToDestructiveMigration`. Never rewrite `name`.
- English stays in `name`. User-created categories (`CategoryRepository.create`) get `seed_key = NULL` and are never translated.
- Keys: stable, snake_case, unique across the whole seed; key `k` ⇔ string resource `default_category_<k>` in `values/strings.xml` and `values-ru/strings.xml`.
- CSV export unchanged.
- Build/test commands (Windows, repo root `D:/projects/Finora`): unit `.\gradlew.bat :app:testDebugUnitTest --tests <FQN>`; instrumented `.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=<FQN>"` (emulator-5554 is connected).
- Commit only the files you touched (`git add <paths>`), never `git add -A`.

## Review Focus

1. Same seed name under several types (INCOME "Gifts"/"Other", TRANSFER "Other") — each must get its own key in migration and seed, not the EXPENSE one. → Task 2 migration test.
2. A user top-level "Taxi" (seed "Taxi" is a child of "Transport") must not get a key. → Task 2 migration test.
3. Seed child whose parent was renamed (e.g. "Groceries" under "Meals") must stay NULL. → Task 2 migration test.
4. Editing a seeded category in Russian and typing the English name "Food" must store "Food" and clear the key (shown "Food" afterwards). → Task 3 repository test.
5. Old backups (v4 and below) imported get keys through the same chain; the preview lambda must not crash on `seed_key` NULL. → Task 3 compiles the preview path against v5; Task 2 covers the chain via `ALL_MIGRATIONS`.

---

### Task 1: Seed keys and string resources

**Files:**
- Modify: `app/src/main/java/com/yehor/finora/domain/category/DefaultCategories.kt`
- Modify: `app/src/main/res/values/strings.xml`, `app/src/main/res/values-ru/strings.xml` (default category block, ~line 954 / 973)
- Modify: `app/src/test/java/com/yehor/finora/domain/category/DefaultCategoriesTest.kt`

**Interfaces:**
- Produces: `data class DefaultCategory(val key: String, val name: String, val icon: String, val color: Long, val children: List<DefaultCategory> = emptyList())` — `key` is the new FIRST parameter. `DefaultCategories.allKeys: List<String>` (every key, seed order, parents before their children).

Exact keys, in seed order (`parent[children]`):
- EXPENSE: `food[groceries, restaurants_cafes, fast_food, delivery]`, `housing[rent, utilities, maintenance]`, `transport[public_transport, taxi, fuel, parking]`, `phone_internet[mobile, internet]`, `shopping[clothing, electronics, household]`, `health[pharmacy, doctor, insurance]`, `personal_care[haircut, hygiene]`, `entertainment[games, events, sports_fitness]`, `education[courses, books]`, `travel[flights, accommodation]`, `gifts_donations[gifts, charity]`, `subscriptions`, `fees_charges[bank_fees, taxes]`, `other`
- INCOME: `salary, bonus, freelance, investment_income, income_gifts, refunds, income_other`
- TRANSFER: `own_account_transfer, currency_exchange, savings_transfer, investment_deposit, transfer_other`

58 keys total. All except the three new ones already have resources. Add:
- en: `default_category_income_gifts` = `Gifts`, `default_category_income_other` = `Other`, `default_category_transfer_other` = `Other`
- ru: `default_category_income_gifts` = `Подарки`, `default_category_income_other` = `Прочее`, `default_category_transfer_other` = `Прочее`

Update the comment above the block in both files to say resources are keyed by `DefaultCategory.key` (`default_category_<key>`).

- [ ] **Step 1: Write failing tests in `DefaultCategoriesTest`**

```kotlin
@Test fun keysAreUniqueSnakeCaseAndCoverEveryRow() {
    val keys = DefaultCategories.allKeys
    assertEquals(DefaultCategories.totalCount, keys.size)
    assertEquals(keys.size, keys.toSet().size)
    keys.forEach { assertTrue(it, Regex("^[a-z][a-z0-9_]*$").matches(it)) }
}

@Test fun duplicateNamesGetTypeSpecificKeys() {
    assertEquals("gifts", DefaultCategories.expense.single { it.key == "gifts_donations" }.children.first { it.name == "Gifts" }.key)
    assertEquals("income_gifts", DefaultCategories.income.single { it.name == "Gifts" }.key)
    assertEquals("other", DefaultCategories.expense.single { it.name == "Other" }.key)
    assertEquals("income_other", DefaultCategories.income.single { it.name == "Other" }.key)
    assertEquals("transfer_other", DefaultCategories.transfer.single { it.name == "Other" }.key)
}

@Test fun everyKeyHasEnglishAndRussianString() {
    // Gradle runs unit tests with the module dir as working dir.
    listOf("src/main/res/values/strings.xml", "src/main/res/values-ru/strings.xml").forEach { path ->
        val xml = java.io.File(path).readText()
        DefaultCategories.allKeys.forEach { key ->
            assertTrue("$path missing default_category_$key", xml.contains("<string name=\"default_category_$key\">"))
        }
    }
}
```

- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --tests com.yehor.finora.domain.category.DefaultCategoriesTest` — expected: compile FAIL (`key` / `allKeys` unresolved).

- [ ] **Step 3: Implement** — add `key` to `DefaultCategory`, set every key from the list above, add `allKeys` (walk `all`, parent then children), add the six string resources. Fix any other compile break from the new first parameter (`IconKeysTest`, `CategoryPickerModelTest` only read `iconKeys`, expected none).

- [ ] **Step 4: Run** the same command plus `.\gradlew.bat :app:testDebugUnitTest` — expected: PASS.

- [ ] **Step 5: Commit** — `feat(categories): stable seed keys for default categories`

---

### Task 2: Schema v5, seed and `MIGRATION_4_5`

**Files:**
- Modify: `app/src/main/java/com/yehor/finora/data/db/Entities.kt` (`CategoryEntity`)
- Modify: `app/src/main/java/com/yehor/finora/data/db/FinoraDatabase.kt` (`VERSION = 5`, comment noting 4→5 is manual `MIGRATION_4_5`)
- Modify: `app/src/main/java/com/yehor/finora/data/db/Migrations.kt`
- Modify: `app/src/main/java/com/yehor/finora/data/db/DefaultCategorySeedCallback.kt`
- Create: `app/schemas/com.yehor.finora.data.db.FinoraDatabase/5.json` (generated by the build)
- Create: `app/src/androidTest/java/com/yehor/finora/MigrationV5Test.kt`
- Modify: `app/src/androidTest/java/com/yehor/finora/DefaultCategorySeedTest.kt`

**Interfaces:**
- Consumes: `DefaultCategory.key`, `DefaultCategories.all`, `DefaultCategories.allKeys` (Task 1).
- Produces: `CategoryEntity(..., @ColumnInfo(name = "seed_key") val seedKey: String? = null)` — last parameter, default null so existing constructor calls compile. `val MIGRATION_4_5: Migration`; `ALL_MIGRATIONS = arrayOf(MIGRATION_3_4, MIGRATION_4_5)`.

Migration: `ALTER TABLE category ADD COLUMN seed_key TEXT`, then for each `(type, parent)` in `DefaultCategories.all` (and each child) one `UPDATE` with bind args. Backfill rule (spec): key goes to the lowest-`id` row with `seed_key IS NULL` whose `name` and `type` equal the seed entry and — top-level: `parent_id IS NULL`; child: its parent row has the seed parent's name, the same type, and `parent_id IS NULL`. Shape:

```sql
-- top-level
UPDATE category SET seed_key = ? WHERE id = (
  SELECT MIN(id) FROM category WHERE seed_key IS NULL AND name = ? AND type = ? AND parent_id IS NULL)
-- child
UPDATE category SET seed_key = ? WHERE id = (
  SELECT MIN(c.id) FROM category c JOIN category p ON c.parent_id = p.id
  WHERE c.seed_key IS NULL AND c.name = ? AND c.type = ? AND p.name = ? AND p.type = c.type AND p.parent_id IS NULL)
```

`type` binds `CategoryType.name`. Seed callback: `put("seed_key", category.key)`.

- [ ] **Step 1: Write `MigrationV5Test`** (pattern: `MigrationV4Test`, `helper.createDatabase(name, 4)`, raw `INSERT INTO category (id, name, icon, color, type, parent_id, created_at)`, then `helper.runMigrationsAndValidate(name, 5, true, MIGRATION_4_5)` and read `SELECT id, seed_key FROM category`). Tests and assertions:
  - `seededRowsGetKeys`: rows (1 Food EXPENSE top), (2 Groceries EXPENSE parent 1), (3 Gifts & Donations EXPENSE top), (4 Gifts EXPENSE parent 3), (5 Gifts INCOME top), (6 Other EXPENSE top), (7 Other INCOME top), (8 Other TRANSFER top) → keys `food, groceries, gifts_donations, gifts, income_gifts, other, income_other, transfer_other`.
  - `renamedAndUserRowsStayNull`: (1 Meals EXPENSE top), (2 Groceries EXPENSE parent 1), (3 Taxi EXPENSE top), (4 Food INCOME top) → all NULL.
  - `duplicatesGetOneKey`: (1 Food EXPENSE top), (2 Food EXPENSE top) → 1 = `food`, 2 = NULL.
  - `namesAreUntouched`: after migration every `name` equals what was inserted.
  - `fullChainFromV1`: `createDatabase(name, 1)` then `runMigrationsAndValidate(name, 5, true, *ALL_MIGRATIONS)` succeeds.
- [ ] **Step 2: Extend `DefaultCategorySeedTest`** with `seedWritesEveryKey`: on a fresh seeded DB, `getAll().map { it.seedKey }` equals `DefaultCategories.allKeys` (sorted by id; seed inserts in the same order) and no row has NULL.
- [ ] **Step 3: Run** both classes via `connectedDebugAndroidTest` — expected: compile FAIL (`MIGRATION_4_5`, `seedKey` unresolved).
- [ ] **Step 4: Implement** entity column, `VERSION = 5`, `MIGRATION_4_5`, `ALL_MIGRATIONS`, seed column. Build (`.\gradlew.bat :app:assembleDebug`) to export `5.json`; confirm the file exists and has `seed_key` in the `category` entity.
- [ ] **Step 5: Run** `MigrationV5Test`, `DefaultCategorySeedTest`, `MigrationV4Test`, `MigrationInfrastructureTest` — expected: PASS.
- [ ] **Step 6: Commit** (include `5.json`) — `feat(db): v5 category.seed_key with seed and backfill migration`

---

### Task 3: Display, rename and backup preview by key

**Files:**
- Modify: `app/src/main/java/com/yehor/finora/data/settings/DefaultCategoryNames.kt`
- Modify: `app/src/main/java/com/yehor/finora/data/db/Daos.kt` (`CategoryDao.updateDetails`)
- Modify: `app/src/main/java/com/yehor/finora/data/repo/CategoryRepository.kt` (`toDomain`, `update`)
- Modify: `app/src/main/java/com/yehor/finora/data/dataio/BackupImporter.kt` (constructor lambda, `enrichProblems` query)
- Modify: `app/src/main/java/com/yehor/finora/data/repo/BackupRepository.kt:53` (method reference)
- Modify: `app/src/androidTest/java/com/yehor/finora/DefaultCategoryNamesTest.kt`, `app/src/androidTest/java/com/yehor/finora/TestCategoryNames.kt`
- Create: `app/src/test/java/com/yehor/finora/data/settings/DefaultCategoryNamesKeysTest.kt`

**Interfaces:**
- Consumes: `CategoryEntity.seedKey`, `DefaultCategories.allKeys`.
- Produces:
  - `fun display(name: String, seedKey: String?): String` and `fun display(name: String, seedKey: String?, lang: AppLanguage): String` — localized string when `seedKey` is in the map, else `name`. Old `display(stored)` overloads and `BY_ENGLISH_NAME` are removed.
  - `internal val BY_KEY: Map<String, Int>` in the companion (key → `R.string.default_category_<key>`), all 58 keys.
  - `CategoryDao.updateDetails(id: Long, name: String, seedKey: String?, icon: String?, color: Long?)`.
  - `BackupImporter(context, liveDb, categoryDisplayName: (String, String?) -> String = { name, _ -> name })`; preview query `SELECT id, name, seed_key FROM category`.
  - `fun testDefaultCategoryNames(controller: AppLocaleController = AppLocaleController(context)): DefaultCategoryNames`.

`CategoryRepository.update(id, name, icon, color)` rule (spec): load the entity; if `name == defaultNames.display(entity.name, entity.seedKey)` → write stored `name` and `seedKey` unchanged (icon/color only); otherwise → write `name` and `seedKey = null`. Language flow / config-change handling in `DefaultCategoryNames` stays as is. Update the class KDoc to describe key-based translation.

- [ ] **Step 1: Write the JVM test `DefaultCategoryNamesKeysTest`**

```kotlin
@Test fun mapCoversExactlyTheSeedKeys() =
    assertEquals(DefaultCategories.allKeys.toSet(), DefaultCategoryNames.BY_KEY.keys)

@Test fun everyKeyPointsAtItsNamedResource() = DefaultCategoryNames.BY_KEY.forEach { (key, res) ->
    assertEquals(key, R.string::class.java.getField("default_category_$key").getInt(null), res)
}
```

(If `BY_KEY` in a private companion is not reachable, make the companion `internal`.)

- [ ] **Step 2: Rewrite `DefaultCategoryNamesTest`** (instrumented). Build `val controller = AppLocaleController(context)`, `names = testDefaultCategoryNames(controller)`; `@After` calls `controller.setLanguage(AppLanguage.SYSTEM)`. Tests:
  - `translatesByKey`: `display("Food", "food", ENGLISH) == "Food"`; `display("Food", "food", RUSSIAN) != "Food"`.
  - `userNameMatchingSeedIsNotTranslated`: `display("Taxi", null, RUSSIAN) == "Taxi"`.
  - `unknownKeyFallsBackToName`: `display("X", "no_such_key", RUSSIAN) == "X"`.
  - `createdCategoryHasNoKey`: `repo.create("Taxi", EXPENSE, null, null, null)` → entity `seedKey == null`.
  - `iconOnlyEditKeepsKey`: insert `CategoryEntity(name = "Food", seedKey = "food", type = EXPENSE, …)`; set language RUSSIAN; `repo.update(id, names.display("Food", "food"), "groceries", null)` → name `"Food"`, seedKey `"food"`, icon `"groceries"`.
  - `renameClearsKey`: same entity; `repo.update(id, "Dining", null, null)` → name `"Dining"`, seedKey `null`.
  - `renameToEnglishNameStaysAsTyped`: same entity; language RUSSIAN; `repo.update(id, "Food", null, null)` → name `"Food"`, seedKey `null`; `repo.observeAll().first()` shows `"Food"`.
- [ ] **Step 3: Run** both — expected: compile FAIL.
- [ ] **Step 4: Implement** the interfaces above; update `BackupRepository` to pass `defaultCategoryNames::display` resolving to the 2-arg overload. Fix every other `updateDetails` / `display` caller the compiler reports.
- [ ] **Step 5: Run** `DefaultCategoryNamesKeysTest`, full `:app:testDebugUnitTest`, and instrumented `DefaultCategoryNamesTest`, `CategoryRepositoryTest`, `SharedFlowsTest`, plus any backup importer instrumented test that exists (`grep -l BackupImporter app/src/androidTest`) — expected: PASS.
- [ ] **Step 6: Commit** — `feat(categories): translate default categories by seed_key`
