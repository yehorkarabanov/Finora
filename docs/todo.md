multi currency sorting for transactions page

@docs/superpowers/specs/2026-11-11-ci-lint-hooks-design.md 

add optional password for data backup
add backup to google drive

performance issue, especially when switching screens (dashboard -> transactions)

release build crashes on launch (debug is fine):
`IllegalAccessError: Class kotlin.collections.i extended by class so is inaccessible` from
androidx.startup InitializationProvider / ProcessLifecycleInitializer. Suspect R8
`optimization { packageScope = androidx/kotlin/kotlinx }` in app/build.gradle.kts (unconfirmed).
Also: release has no signingConfig.
