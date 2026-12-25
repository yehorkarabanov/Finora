# App lock

Issue: #121. Size: a small change. Agreed with the owner on 2026-12-24; points marked *(my call)* were not discussed.

## Intent

The phone is unlocked and in someone else's hands. Finora should not show them balances and transactions.

## What the user gets

- **Settings → Security → "App lock"**, off by default. The phone's own fingerprint, face or PIN, nothing to set up in
  Finora. Turning it on or off asks for it once, so nobody can switch it off on an open app.
- With the lock on, Finora asks at launch and after **one minute** in the background *(my call)*. A shorter trip (the
  file picker, a message) does not ask.
- In the list of recent apps the content is hidden. Screenshots inside the app still work *(my call)*.
- An open form is still there after unlocking.
- No screen lock on the phone: the switch stays off, the row says why, and a tap opens the phone's security settings.
- If the phone's lock is removed later, Finora opens without asking: removing it needed the PIN, and otherwise the owner
  would lose their data.

**Non-goals:** a PIN of Finora's own; encrypting the database (it is in the app's private storage, on an encrypted
phone); hiding amounts only.

## Approaches

1. **Android's own `BiometricPrompt`** (chosen). `minSdk` is 33, so everything needed is in the platform.
2. `androidx.biometric`. The same prompt plus support for phones older than ours: a dependency for nothing.
3. A PIN of our own. One more secret to forget, with no way back.

## How it is built

- `domain/security/AppLockPolicy`: when a return from the background locks. Pure.
- `data/security/AppLockRepository`: the switch, in `SharedPreferences` like the update check. It belongs to the phone:
  no backup has it, and a restore or a wipe keeps it.
- `ui/security/AppLockGate`: at a cold start the app's content is not composed until the first unlock. After that the
  lock is a window of its own over everything, sheets and dialogs included, and what is below keeps its state.
