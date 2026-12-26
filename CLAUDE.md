for ui design use docs/ui-design-system.md use components where it's needed and if it violates DRY
principles create new one and update docs.

Tests. On this computer run the unit tests and only the instrumented classes of the screens you
changed: `pwsh scripts/device-tests.ps1 PaymentSheetTest, SplitSheetTest`. It uses an emulator of its
own (320x640, no window) and refuses to start when memory is short; then leave them to GitHub and say
so. Never run the whole instrumented suite here: GitHub does, in four parts, on every PR. Never test
on the user's emulator (`Medium_Phone_API_37.0`, emulator-5554): it has their data.
