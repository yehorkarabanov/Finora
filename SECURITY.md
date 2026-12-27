# Security policy

## Supported versions

Only the [latest release](https://github.com/yehorkarabanov/Finora/releases/latest) gets security
fixes. Older versions are not patched; update to the latest APK.

## Reporting a vulnerability

Please do not open a public issue for a security problem.

Report it privately through
[GitHub private vulnerability reporting](https://github.com/yehorkarabanov/Finora/security/advisories/new)
(the **Security** tab → **Report a vulnerability**). Only the maintainer sees the report.

Helpful details:

- the app version (Settings → About) and the Android version;
- what an attacker can do, and what they need first (physical access, a crafted backup file, a
  network position, …);
- steps to reproduce, or a proof of concept.

Reports are handled on a best-effort basis. Once a fix is released, the advisory is published
and the reporter is credited unless they ask not to be.

## Scope

Finora keeps all data on the device. The one copy outside it is Android's own Google backup, encrypted with the
phone's screen lock; it can be switched off in More > Data. In scope:

- the app's local database, backup creation and restore (a backup is an SQLite file that
  restore must validate), and CSV export;
- the exchange-rate download (the app's only network traffic);
- the optional self-hosted server in `server/`: what it, its storage or its admin can learn about a user
  ([what they should](server/docs/encryption.md)), and what one user can do to another;
- the release pipeline in `.github/workflows/` and the signed APKs on GitHub Releases.

Out of scope: problems that need a rooted or already compromised device, and issues in
third-party libraries that are already reported upstream (Dependabot tracks those).
