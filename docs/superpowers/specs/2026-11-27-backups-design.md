# Backups: Android Google backup + password-protected export

Issues: #14 (Google Drive backup), #13 (password for backups). Size: project.

> **Status, 2026-12-24.** Part 1 (#14) is built; part 2 (#13) is not. What came out differently:
> - The agent refreshes the snapshot itself, right before each copy. There is no daily job: the date on the Data screen is
>   when Android really took a copy, not when we prepared one.
> - The restored snapshot is opened before the app's first screen, so there is no flash of an empty app and no restart. A
>   message says what came back; there is no Undo, "Delete all data" does the same.
> - Switching off and "Delete all data" send a small marker instead of nothing, because Android keeps the last copy.
> - An app without accounts never replaces the copy. Nor does any app while a copy that came back could not be opened: it
>   is tried again at every start, and a dialog asks to try again or to start without it (since 2026-12-26).
> - The dismissed notice about the screen lock is remembered per phone.
> - 100,000 operations: 21.5 MB, 9.6 MB gzipped (`generate-seed-db.mjs out.db 60`), so 25 MB is about 250,000.
> - **Still open:** whether Google copies an APK that is not from Play. Android's source has no such check, Google's
>   documentation says nothing. `scripts/verify-google-backup.ps1 -Google` answers it on a phone.

## Intent

Most users are already signed in to Google on their phone. If the phone is lost or replaced, their Finora data should
come back when they reinstall the app, without them having to remember to export anything. Separately, a backup file
the user exports and keeps (cloud folder, messenger, USB) can be protected with a password.

## Product decision (overrides the PRD)

`docs/requirements.md` §3 lists "Cloud storage" as out of scope, and NFR-03 forbids sending financial data to outside
services. The owner has decided to allow **Android's built-in Google backup** for this one purpose. Conditions:
- Only an **end-to-end encrypted** backup is allowed. It is encrypted with the phone's screen lock, so Google can't read
  it. `disableIfNoEncryptionCapabilities="true"` enforces this (API 31+; minSdk is 33). A phone with no screen lock
  gets no cloud backup.
- Only one file is backed up: a database snapshot.
- The user can switch it off in the app.

Record this decision in `docs/ui-design-system.md` §8 and `docs/requirements.md` §3.

## Approaches (for #14)

1. **Android's built-in Google backup (Auto Backup)** — chosen. Nothing to sign in to and no Google Cloud setup. It
   restores automatically on install, on a new phone or after reinstalling.
2. Uploads to Google Drive's app folder from the app itself — rejected. It needs Google sign-in, a Google Cloud project
   and OAuth setup, possibly Google's app verification, and Google Play services. It does give a browsable list of
   backups and a schedule we control, but the owner prefers no sign-in at all.
3. Both — rejected: both costs, and the Auto Backup part still can't take our password.

**Limitations of Android backup that we accept:** Android decides when it runs (about daily, while charging and on
Wi-Fi). Users can't browse or choose versions. It only restores on install. The quota is 25 MB per app. Our password
can't be applied to it (#13 covers the manual export file).

## 1. Google backup (#14)

### What gets backed up

Backing up the live `finora.db` directly is unsafe: Room uses WAL, so the main file can be out of date or
inconsistent with its `-wal`. Instead:

- A **snapshot** `files/cloud-backup/finora-snapshot.db.gz` is the only file included in backup. The snapshot is a
  `VACUUM INTO` copy compressed with gzip, made with the same steps as `BackupExporter` (`VACUUM INTO` + `verifySnapshot`).
- **Keeping it fresh:** a custom `BackupAgent` (`android:backupAgent`, `android:fullBackupOnly="true"`) rebuilds the
  snapshot in `onFullBackup` and then calls `super.onFullBackup`, so every backup carries current data. As a fallback,
  the snapshot is also refreshed by a daily `WorkManager` job (charging, battery not low), in case a manufacturer's
  build ignores the agent hook. *(the builder picks one or both after testing on a real device)*
- `data_extraction_rules.xml`:
  - `<cloud-backup disableIfNoEncryptionCapabilities="true">` includes **only** that snapshot file and excludes
    everything else, including the live database, `-wal` and `-shm`.
  - `<device-transfer>` includes the same file, so moving to a new phone over cable or Wi-Fi also carries the data.
    *(my call)*
- `allowBackup` becomes `true` in every build. The `-PbackupVerification` property is removed, or kept only for the
  script below.

### Restore

Auto Backup puts files back before the app's first launch. The real database is never overwritten by Android. On
startup:
- If a restored snapshot exists **and** the live database has no user data (only the seeded defaults), it goes
  through the existing `BackupImporter.stage` → `commit` pipeline: all the validation, the version check
  (`user_version ≤ VERSION`, then the normal Room migrations), and the integrity checks.
- The user sees a one-time banner on the first screen, "Restored N transactions from your Google backup", with an
  Undo while the banner is showing. *(my call: we restore automatically, since the user reinstalled expecting their
  data)*
- If the live database already has data, the snapshot is ignored and later overwritten.

### User control

The Data screen gets a `SwitchRow`, "Back up to Google account", **on by default** *(my call: it's end-to-end
encrypted, and the point is that it works without the user remembering)*. Under it is one line of status: the last
snapshot time and its size. Turning it off deletes the snapshot file, so the next backup contains nothing. A note
says the phone's own backup setting (Settings › Google › Backup) must also be on, and that without a screen lock
nothing is backed up.

### No screen lock: telling the user

`KeyguardManager.isDeviceSecure()` (no permission needed) tells whether the phone has a screen lock. Without one,
nothing is backed up (`disableIfNoEncryptionCapabilities`). The phone's own "Back up to Google" setting can't be read
by a normal app, so the screen lock is the only problem we report. The check runs every time a screen is shown, so
everything below disappears as soon as a lock is set.

1. **Data screen status line (always):** while the switch is on and the phone has no lock, the status line becomes a
   warning: "Not backing up: this phone has no screen lock. Google needs it to encrypt your backup." It has a
   "Set screen lock" action that opens `Settings.ACTION_SECURITY_SETTINGS` (falling back to `ACTION_SETTINGS`).
2. **A one-time Dashboard banner:** a dismissible `StatusBanner` with the same message and action. It's shown only
   when **all** of these hold:
   - the phone has no lock;
   - the backup switch is on;
   - there is data worth losing: ≥ 10 non-opening operations **or** the first operation is ≥ 7 days old *(my call)*;
   - it hasn't been dismissed before.

   Dismissing it is permanent: an `app_setting` key, so it's also restored with a backup. It isn't shown on first
   launch.
3. Later: the new-user guide (#72) gets one backup step using the same check. Not part of this spec.

Rejected: a prompt on every launch. It nags, and it ignores users who choose to have no screen lock.

### Size check (required before release)

Measured today with the seed generator (`scripts/seed-db/generate-seed-db.mjs`, schema v3):

| Dataset | Operations | DB size | gzip |
|---|---|---|---|
| 3 years | 5,054 | 1.1 MB | 0.46 MB |
| 10 years | 16,757 | 3.2 MB | 1.4 MB |

That's about 190 bytes per operation raw and about 85 bytes gzipped, so the 25 MB quota fits roughly 300k operations
when gzipped. Even so, the builder must:
1. Update the seed generator to the current schema (with all indexes as of the account-order migration) and add a
   stress preset: **100k operations** (about 30 years of heavy use) with tags and transfers. Record raw and gzipped
   snapshot sizes in `docs/performance/overview.md`.
2. Time `VACUUM INTO` + gzip for the 100k dataset on a real mid-range device. If it takes over ~5 s, keep the snapshot
   work in WorkManager only, not in the agent hook.
3. In the app: if a snapshot ever goes over **20 MB** (a margin below 25 MB), skip it, keep the previous one, and show
   a warning on the Data screen, "Too much data for Google backup — export manually". Android otherwise fails
   silently above the quota.

### Verification

Update `scripts/verify-backup-exclusion.ps1` into a backup **inclusion** check. After backup, uninstall and reinstall,
check that the data is restored, and check that nothing other than the snapshot file is in the backup set. Keep the
positive/negative-control structure the script already has.

## 2. Password for exported backups (#13)

- **Export:** the backup export flow gets an optional "Protect with password" field (password plus confirmation). It's
  empty by default, which means a plain `.db` exactly as today.
- **Format** *(my call)*: the magic header `FINORA-ENC\x01`, then the KDF parameters, a 16-byte salt, a 12-byte nonce,
  and an AES-256-GCM ciphertext of the gzipped snapshot. The key comes from PBKDF2-HMAC-SHA256 (built into Android, no
  new dependency) with ≥ 600k iterations, the number stored in the header so it can change later. The file extension
  is `.finora` *(my call)* so it isn't mistaken for a plain SQLite file.
- **Import:** `BackupImporter.stage` detects the header and asks for the password in a dialog. A wrong password gets a
  clear "Wrong password" (GCM authentication fails) and can be retried. After decryption, all existing validation runs
  unchanged.
- There is no recovery and no hint: the field explains "If you forget it, this backup cannot be opened."
- The Google backup snapshot is **not** password-protected (Android has no way to ask for a password at restore). Its
  protection is the screen-lock encryption above.
- Tests: round trip; wrong password; a damaged file (bad tag); a plain old `.db` still imports; header version check.

## Left to the builder

The `BackupAgent` hook versus the WorkManager-only approach (after the device test); the exact PBKDF2 iteration count
after timing it on a device (aim for ~0.5 s); string resources (EN/RU); the layout of the export password field
following the design system's form patterns.
