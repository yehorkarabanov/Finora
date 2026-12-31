@AGENTS.md

for ui design use docs/ui-design-system.md and build screens from its components. When something would
be drawn a second time, extend the shared component with a variant; create a new component only when
none fits. Update the document with either change.

instrumented tests: here only the classes of changed screens, with `scripts/device-tests.ps1`; never
the whole suite (GitHub runs it) and never on the user's emulator (emulator-5554).

builds and tests: do several steps, then build once. While working, run only the test classes you
touched (`gradlew :app:testDebugUnitTest --tests '*Name*'`); the whole unit suite once, before the PR.
