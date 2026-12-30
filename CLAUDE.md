@AGENTS.md

for ui design use docs/ui-design-system.md use components where it's needed and if it violates DRY
principles create new one and update docs.

instrumented tests: here only the classes of changed screens, with `scripts/device-tests.ps1`; never
the whole suite (GitHub runs it) and never on the user's emulator (emulator-5554).

MCP: a new or changed feature of the app (a kind of record, a field, an action on records) has to work through the server's
MCP tools too, in the same PR, or be listed as left out with the reason: server/docs/mcp.md has the list and the steps.
prefer a parameter of an existing tool to a new tool, the tools must stay under the size that server/tests checks.
