# Voice and AI assistant integration (Gemini; Claude if possible)

Issue: #69. Size: project, **gated on a spike**: the platform's status is unclear, so nothing beyond the spike gets
built until it shows what works on the owner's phone.

## Intent

The owner wants to say "Hey Google, I spent 10 USD from my bank on new jeans" and have Finora record it, without
opening the app. If the Claude mobile app can do the same, even better.

## What's known (Nov 2026; mostly secondary sources, to verify in the spike)

- **App Actions (`shortcuts.xml`, the original idea in the issue)** were built for Google Assistant. Whether Gemini
  calls them is disputed. One developer reports it doesn't, and the docs carry no clear statement either way.
- **AppFunctions (`androidx.appfunctions`, Android 16+)** is the direction Google is pushing. The app exposes typed
  functions that run on the device, and a caller with the `EXECUTE_APP_FUNCTIONS` permission (Gemini, or other agents)
  invokes them. Reports disagree on whether Gemini calling third-party apps is generally available or still a
  trusted-tester preview (the "Connected Apps" preview from Oct 2026).
- **Claude:** no official source confirms that the Claude Android app calls local app functions or intents of
  third-party apps. Claude supports remote MCP connectors, but that needs a server reachable from the internet, which
  goes against Finora being local-only (NFR-01/03). It's rejected. **If Claude adopts AppFunctions, the same functions
  would work with no extra code**, which is one more reason to build on AppFunctions.

## Approaches

1. **AppFunctions** (chosen, subject to the spike). One on-device integration that any authorized assistant can use. It
   works offline, and no data leaves the phone except what the user says to the assistant.
2. App Actions `shortcuts.xml` with built-in intents — kept only as the spike's comparison. It's tied to Assistant, and
   Gemini support is doubtful.
3. **Deep link `finora://add?...`** that opens a **prefilled editor** — a cheap fallback that works with anything that
   can open a link (Gemini/Claude if they can, Tasker, home-screen shortcuts). The user always confirms in the app.

Plan: options 1 and 3 together. Both feed the same "draft transaction" model.

## Step 0: the spike (throwaway, must come first)

On the owner's phone:
1. A minimal AppFunction `createExpenseDraft(amount, currency, note)` that only logs and shows a notification. Check
   whether Gemini discovers and calls it, and what has to be enabled (developer options, preview enrolment, Gemini
   settings).
2. The same check with a `shortcuts.xml` capability, for comparison.
3. Check whether the Claude app can call the AppFunction or open a `finora://` link.
4. Record the results, versions and required settings in this spec, then decide: build option 1, option 3, or both.

## Design (after a positive spike)

**Functions (AppFunctions):**
- `listAccounts()` returns the id, name, type and currency of active accounts. `listCategories(type)` returns the id,
  name and parent. These let the assistant resolve "my bank" → an account and "jeans" → Clothing itself, so the app
  doesn't need to understand language.
- `createTransaction(type, amount, currency?, accountId, categoryId?, note?, tags?, occurredAt?)` validates with the
  same rules as the editor (`AccountDraftValidator` / operation validation), saves, and returns a short summary: "−10.00
  USD · Bank · Clothing". The assistant confirms with the user before calling, per Gemini's own reported behaviour.
- **Currency differs from the account's** *(my call)*: convert at the cached rate with `RateConverter`, store it in the
  account's currency, and add the original amount to the note ("10 USD"). If there's no rate, the call fails with a
  readable error, and nothing is saved and nothing is guessed.
- Account not specified: if there's exactly one active account, use it; otherwise fail with "Which account?". The
  assistant asks the user.

**Deep link:** `finora://add?type=expense&amount=10&currency=USD&account=<id or name>&category=<id or name>&note=...`
opens the editor prefilled, and never saves without the user tapping Save. Unknown values are left empty rather than
rejected.

**Privacy:** the functions expose only names and ids needed to pick an account or category. No balances, no history.
Document the override of NFR-03 (data shared with an assistant the user chose) in `docs/requirements.md`.

**Tests:** parameter validation, currency conversion and the no-rate error, the one-account default, deep-link
parsing.

## Left to the builder

Everything after the spike depends on its results: the library version, required manifest entries, how the functions
are described so the assistant chooses them, and whether `listAccounts` and `listCategories` are needed or the
platform passes the app's entities differently.
