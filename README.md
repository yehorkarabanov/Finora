<p align="center">
  <img src="docs/icon/icon.jpg" alt="Finora icon" width="140" />
</p>

<h1 align="center">Finora</h1>

<p align="center">
  <b>Finora</b> is a private, offline-first personal finance tracker for <b>Android</b>.
  Multiple accounts, each in its own currency, with <code>EN</code>, <code>RU</code> and <code>UK</code> locales.
  Built with <b>Kotlin</b>, <b>Jetpack Compose</b> and <b>Room</b>. No sign-up, no servers, no ads.
</p>

<p align="center">
  <a href="https://github.com/yehorkarabanov/Finora/releases/latest"><img alt="Latest version" src="https://img.shields.io/github/v/release/yehorkarabanov/Finora?label=version&color=10D9A0&style=for-the-badge&labelColor=20232A&logo=android&logoColor=white" /></a>
  <a href="#install"><img alt="Min SDK 33" src="https://img.shields.io/badge/min_SDK-33_(Android_13)-3DDC84?style=for-the-badge&labelColor=20232A&logo=android&logoColor=white" /></a>
  <a href="#release"><img alt="Target SDK 37" src="https://img.shields.io/badge/target_SDK-37-3DDC84?style=for-the-badge&labelColor=20232A&logo=android&logoColor=white" /></a>
  <a href="LICENSE"><img alt="License MIT" src="https://img.shields.io/badge/license-MIT-F7DF1E?style=for-the-badge&labelColor=20232A&logo=opensourceinitiative&logoColor=white" /></a>
</p>

<p align="center">
  <a href="https://kotlinlang.org"><img alt="Kotlin 2.5" src="https://img.shields.io/badge/Kotlin-2.5-7F52FF?style=flat-square&labelColor=20232A&logo=kotlin&logoColor=white" /></a>
  <a href="https://developer.android.com/compose"><img alt="Jetpack Compose" src="https://img.shields.io/badge/Compose-BOM_2026.12-4285F4?style=flat-square&labelColor=20232A&logo=jetpackcompose&logoColor=white" /></a>
  <a href="https://m3.material.io"><img alt="Material 3" src="https://img.shields.io/badge/Material-3-757575?style=flat-square&labelColor=20232A&logo=materialdesign&logoColor=white" /></a>
  <a href="https://developer.android.com/training/data-storage/room"><img alt="Room 2.8" src="https://img.shields.io/badge/Room-2.8-003B57?style=flat-square&labelColor=20232A&logo=sqlite&logoColor=white" /></a>
  <a href="https://dagger.dev/hilt"><img alt="Hilt 2.61" src="https://img.shields.io/badge/Hilt-2.61-FF6F00?style=flat-square&labelColor=20232A&logo=google&logoColor=white" /></a>
  <a href="https://developer.android.com/topic/libraries/architecture/workmanager"><img alt="WorkManager 2.12" src="https://img.shields.io/badge/WorkManager-2.12-34A853?style=flat-square&labelColor=20232A&logo=android&logoColor=white" /></a>
</p>

<p align="center">
  <a href="https://gradle.org"><img alt="Gradle, AGP 9.5" src="https://img.shields.io/badge/AGP-9.5-02303A?style=flat-square&labelColor=20232A&logo=gradle&logoColor=white" /></a>
  <a href="https://kotlinlang.org/docs/ksp-overview.html"><img alt="KSP" src="https://img.shields.io/badge/KSP-2.3-7F52FF?style=flat-square&labelColor=20232A&logo=kotlin&logoColor=white" /></a>
  <a href="https://mockk.io"><img alt="JUnit and MockK" src="https://img.shields.io/badge/tests-JUnit_%2B_MockK-25A162?style=flat-square&labelColor=20232A&logo=junit5&logoColor=white" /></a>
  <a href="https://docs.github.com/actions"><img alt="GitHub Actions" src="https://img.shields.io/badge/CI-GitHub_Actions-2088FF?style=flat-square&labelColor=20232A&logo=githubactions&logoColor=white" /></a>
  <a href="https://docs.astral.sh/uv"><img alt="uv" src="https://img.shields.io/badge/scripts-Node_%2B_uv-DE5FE9?style=flat-square&labelColor=20232A&logo=python&logoColor=white" /></a>
  <a href="#localization"><img alt="i18n EN, RU and UK" src="https://img.shields.io/badge/i18n-EN_%7C_RU_%7C_UK-10D9A0?style=flat-square&labelColor=20232A&logo=googletranslate&logoColor=white" /></a>
</p>

<p align="center">
  <img src="docs/screenshots/dashboard.png" width="190" alt="Dashboard" />
  <img src="docs/screenshots/transactions.png" width="190" alt="Transactions" />
  <img src="docs/screenshots/accounts.png" width="190" alt="Accounts" />
  <img src="docs/screenshots/statistics.png" width="190" alt="Statistics" />
</p>

___

## Features

| Area             | What it does                                                                                                              |
|------------------|---------------------------------------------------------------------------------------------------------------------------|
| **Guide**        | Nora, the girl from the icon, shows a new user around: a short welcome, one tip at a time on Home, and more than a dozen topics under More, each played on a live little phone in the app's own language and theme. |
| **Accounts**     | Bank, cash, savings, investment. Own currency, icon, colour. Sparkline and per-category breakdown. Archive keeps history. |
| **Debts**        | One account per person, created by typing a name in a transaction. Settled debts fold away and come back by themselves. Not in the total unless you say so. |
| **Split expense** | One bill for several people: equally, by fractions, percent or exact amounts. The card shows the full amount, debts grow by the shares, only your share counts as spending. |
| **Several accounts** | One bill paid from two or more of your accounts: one entry in the list, and each account keeps its own part. |
| **Events**       | Collect everybody's purchases before a party or on a trip, tap who had what, and split them later, by hand or with the answer of any AI chat you paste. See who owes whom and why, settle it with the fewest transfers, and watch the money come back. |
| **Transactions** | Expense, income, transfer from one keypad-first editor. Cross-currency transfers store both amounts.                      |
| **Search**       | Description search plus filters by type, date range, categories, tags, amount. Paged, grouped by day.                     |
| **Categories**   | Hierarchical. A transaction can sit on a parent. Parent totals roll up children.                                          |
| **Tags**         | Free-form labels across categories. Tag ranking and tag statistics.                                                       |
| **Recurring**    | Daily, weekly, monthly, yearly, custom. Pause, skip, edit future. Missed runs caught up exactly once.                     |
| **Statistics**   | Expenses, income, tags, accounts. Week, month, year. Daily curve, category split, drill-down.                             |
| **Data**         | Full `.db` backup and restore. Filtered CSV export. Delete all data (10 s wait, then a second confirm). |
| **Google backup** | Android copies one encrypted snapshot to your Google account, about once a day, and brings it back when you install Finora on a new phone. Needs a screen lock. Can be switched off. |
| **Google Pay**   | Off by default. After a payment by phone, offers to add it with the shop, amount, account and category filled in. Reads only Google Wallet notifications, on the phone. |
| **Rates**        | Frankfurter (ECB) rates, cached offline. Used only for transfers and `≈` totals.                                          |
| **Updates**      | Checks GitHub for the latest release tag once a day and offers a newer version when you open the app. "Don’t show again" or the switch in Settings turns both off; manual checks remain available. Sends nothing about you or your data. |
| **App lock**     | Off by default. Opens with the phone's fingerprint, face or PIN.                                                          |

Privacy rule: Home shows no total-wealth figure. The valuation lives on the Accounts tab.

___

## Meet Nora

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/guide-welcome.png" width="190" alt="Nora says hello on the first launch" /><br/><sub>First launch</sub></td>
    <td align="center"><img src="docs/screenshots/guide-chapter.png" width="190" alt="A chapter about debts, with Nora beside a drawn phone" /><br/><sub>A chapter</sub></td>
    <td align="center"><img src="docs/screenshots/guide-contents.png" width="190" alt="The guide's table of contents" /><br/><sub>All topics, under More</sub></td>
    <td align="center"><img src="docs/screenshots/guide-home.png" width="190" alt="Nora's card on Home" /><br/><sub>One tip at a time</sub></td>
  </tr>
</table>

She explains what isn't obvious: how a debt differs from an account, how to split a bill, what the gestures do. The
phone beside her is drawn with the app's real components, so it never goes out of date. How it works and how to add a
topic: [`docs/guide.md`](docs/guide.md). She has five personalities to choose from, from classic to tsundere:
[`docs/nora.md`](docs/nora.md).

___

## Screenshots

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/editor.png" width="190" alt="Keypad editor" /><br/><sub>Keypad editor</sub></td>
    <td align="center"><img src="docs/screenshots/editor-details.png" width="190" alt="Details sheet" /><br/><sub>Details sheet</sub></td>
    <td align="center"><img src="docs/screenshots/dashboard-light.png" width="190" alt="Dashboard, light" /><br/><sub>Dashboard, light</sub></td>
    <td align="center"><img src="docs/screenshots/statistics-light.png" width="190" alt="Statistics, light" /><br/><sub>Statistics, light</sub></td>
  </tr>
</table>

Screenshots use the synthetic demo database from `scripts/seed-db`.

___

## Project structure

```
Finora/
├── app/
│   ├── schemas/                 # Room schema JSON per version, used by migration tests
│   └── src/
│       ├── main/java/com/yehor/finora/
│       │   ├── data/            # Room DB, DAOs, repositories, backup/CSV I/O, rates client
│       │   ├── domain/          # pure Kotlin: money, operations, recurring, analytics
│       │   ├── designsystem/    # "Obsidian" theme, motion, icons, charts, components
│       │   ├── ui/              # feature screens + ViewModels, Navigation 3 shell
│       │   └── di/              # Hilt modules
│       ├── test/                # JVM unit tests
│       └── androidTest/         # instrumented tests: DAOs, migrations, navigation
├── server/                      # optional self-hosted server (Python), not connected to the app yet
├── scripts/                     # seed DB, perf harness, MoneyManager import
├── docs/                        # PRD, design system, performance notes
└── .github/                     # CI, tagged release pipeline, Dependabot
```

___

## Install

Download the signed APK from
the [latest release](https://github.com/yehorkarabanov/Finora/releases/latest).
Requires **Android 13** (API 33) or newer.

___

## Quick start

Requires **JDK 21** and the **Android SDK** with platform 37.

```bash
git clone https://github.com/yehorkarabanov/Finora.git && cd Finora
./gradlew :app:assembleDebug        # build debug APK
./gradlew :app:installDebug         # install on device / emulator
node scripts/seed-db/generate-seed-db.mjs   # optional: demo DB with debts, shared expenses, payments from several accounts and events, restore via More > Data > Import
```

On Windows use `gradlew.bat`. Local release builds without keystore env vars are debug-signed and
install over a debug build without data loss.

___

## Gradle tasks

Run from the repo root.

| Task                             | Description                                 |
|----------------------------------|---------------------------------------------|
| `:app:assembleDebug`             | Debug APK                                   |
| `:app:assembleRelease`           | R8-optimized release APK                    |
| `:app:testDebugUnitTest`         | JVM unit tests                              |
| `:app:connectedDebugAndroidTest` | Instrumented tests, needs device API 33+    |
| `:app:installDebug`              | Install debug build on the connected device |

For a few instrumented classes use `pwsh scripts/device-tests.ps1 PaymentSheetTest, SplitSheetTest`: it builds,
starts a small emulator of its own without a window and stops it afterwards. The whole suite runs on GitHub.

___

## CI and release

| Trigger                                | Pipeline                                                   | Output                        |
|----------------------------------------|------------------------------------------------------------|-------------------------------|
| PR to `master`, push to it             | unit tests ‖ instrumented tests (API 35, 4 emulators)      | required checks for merging   |
| push tag `vX.Y.Z`                      | the same tests ‖ signed build → publish once both pass     | signed APK on GitHub Releases |
| push to `master` (build files), weekly | full Gradle dependency graph sent to GitHub                | Dependabot security alerts    |
| weekly (Dependabot)                    | grouped update PRs for Gradle libraries and GitHub Actions | PRs that go through CI        |
| Dependabot PR, patch bump              | auto-merge (squash) once the required checks pass          | merged without manual action  |
| PR or push that touches `server/`      | server tests ‖ image on x86 and ARM: install, update, roll back | `server-tests` check |
| every night                            | the server's image from the newest base, the same tests    | image on GHCR, if switched on |

`master` needs a PR (squash merge) with `unit-tests` and `instrumented-tests` green; only an
admin can create, move or delete `v*` tags. A PR that only changes docs (`docs/`, `issues/`,
`*.md`, `LICENSE`) or the server (`server/`, except `server/contract/`) skips the tests.
`versionName` comes from the tag (`v1.2.0` → `1.2.0`); `versionCode` is
`major * 10000 + minor * 100 + patch` (`1.2.0` → `10200`), so minor and patch stay below 100.
Any untagged commit builds as `0.0.0-dev`. The release also carries the APK's SHA-256 and the R8
mapping file for crash de-obfuscation.

Release secrets (repository or `release` environment): `RELEASE_KEYSTORE_BASE64`,
`RELEASE_KEYSTORE_PASSWORD` (the keystore is PKCS12, so it opens both the store and the key),
`RELEASE_KEY_ALIAS`.
Pipelines: [`.github/workflows/`](.github/workflows/), [`.github/dependabot.yml`](.github/dependabot.yml).

___

## Optional server

Finora works without any server, and that stays so. [`server/`](server/) has one that you can run yourself, for what a single phone
can't do: debts that both friends agree on, events that everybody fills in, and changes suggested by Claude. Everybody's records stay on their own
phone. It runs on a rented server with a public address as well as on a Raspberry Pi at home. It is complete and tested, but **the app can't connect to it yet**. Try it on a computer: `cd server && uv run demo/run.py`.

___

## Localization

| Locale | Resources                     |
|--------|-------------------------------|
| `en`   | `app/src/main/res/values/`    |
| `ru`   | `app/src/main/res/values-ru/` |
| `uk`   | `app/src/main/res/values-uk/` |

Language is switchable in **Settings**, independent of the system locale.

___

## Documentation

| Doc                                                         | Contents                                                     |
|-------------------------------------------------------------|--------------------------------------------------------------|
| [`requirements.md`](docs/requirements.md)                   | Product requirements: accounts, transactions, currency rules |
| [`ui-design-system.md`](docs/ui-design-system.md)           | "Obsidian" tokens, components, motion, money formatting      |
| [`performance/benchmark.md`](docs/performance/benchmark.md) | Benchmark method, scripts, baseline numbers                  |
| [`performance/overview.md`](docs/performance/overview.md)   | Open performance work in priority order                      |
| [`server/README.md`](server/README.md)                     | The optional server: what it can see, how to install it      |
| [`server/docs/mcp.md`](server/docs/mcp.md)                 | What Claude can do, and how a new feature gets there         |
| [`scripts/move-db/README.md`](scripts/move-db/README.md)    | MoneyManager backup → Finora DB converter                    |

___

## Acknowledgements

Honorable mention to **Denys Shevchenko** ([@LilConsul](https://github.com/LilConsul)) for huge help
with the UI, testing, and the project overall.

___

## Contributing and license

- Tests must pass on both unit and instrumented suites before a release tag.
- New UI goes through the shared components in `designsystem/`; see the design system doc.
- Report security problems privately, see [SECURITY.md](SECURITY.md).
- Licensed under [MIT](LICENSE). Use it freely, keep the copyright notice for **Yehor Karabanov**.
