# Transaction suggestions from Google Wallet

Issue: #122. Size: project. Agreed with the owner on 2026-12-24; points marked *(my call)* were not discussed.

## Intent

A payment by phone takes a second, typing it in takes longer, and small ones are forgotten. Right after the payment
Finora offers to add it, with everything it can know already filled in.

## Product decision (overrides the PRD)

`docs/requirements.md` §3 and NFR-05 rule out imports from payment providers, and the design system says "no
notifications". The owner allows both for this one purpose. Conditions:

- Off by default. Notifications are read on the phone only; nothing is sent anywhere.
- A notification of an app that is not in the list of sources is dropped by its package name, before its text is read.
- **Nothing is saved without the user's Save.**

## What the user gets

1. Pays by phone. Google Wallet shows its notification, and Finora shows its own: "Biedronka · 45.20 zł. Add this
   expense?"
2. A tap opens the usual form with the amount, the shop as the note, the time of the payment, the account and the
   category. "Don't add" drops it. Only the latest payment is in the shade: Android folds several into one group, and
   a tap on a group opens none of them.
3. **Inside the app** the same offer is a small card over the tab bar: when Finora is opened with a new payment waiting,
   or at once when it is open (then there is no notification). It dims nothing, does not cover forms, leaves after
   8 seconds, by a swipe down or by its cross, and comes once per payment. Several new ones are one card, "3 payments to
   add", that opens the list.
4. Whatever was missed waits: Home shows "2 payments to add", which opens the list. A row opens the form, its cross
   drops it. A suggestion not used in 30 days goes away *(my call)*.
5. The account is remembered by card and the category by shop, from the last save. The first time the account is one in
   the payment's currency.

**Another currency.** Paying 10 EUR with a PLN card: the form shows the amount converted at the saved rate, and the note
says "Lidl (10.00 EUR)". The bank's own rate differs a little, so the user can correct it. Without a rate the amount is
left empty: nothing is guessed. When the user then picks an account in another currency, the number stays and the form
says "You paid 10.00 €. The amount is not recalculated, check it" until the amount is changed.

**Already there.** A payment that looks like an entry the user typed in, or a schedule recorded, says so in the list, in
the card and in the form: "Looks already added: Lunch, 12:10", with "Don't add" beside it in the form. The same amount,
currency and kind on the same day (or within six hours) is the same payment, one entry for one payment; what was saved
from another suggestion doesn't count. It is a guess, so nothing is dropped by itself. *(added on 2026-12-26)*

**Switching on.** Settings → "Google Pay suggestions" opens a sheet with the steps: notification access, and permission
to show Finora's notifications. For an APK from GitHub, Android first refuses the access; the sheet says where "Allow
restricted settings" is. The switch is on only while the access is there.

**Non-goals:** bank apps (the place for them is built, see below); payments with a plastic card or online; saving
without the form.

## What a Wallet notification looks like

Google documents nothing. Other open-source apps recorded these:

| Title | Text |
|---|---|
| `LIDL 2306` | `Kwota 136,39 zł – karta Revolut Wspólny` |
| `75. SZ. ABC ÁRUHÁZ` | `HUF804.00 with Revolut Mastercard ••1413` |
| `ALDI Midland` | `$12.50 with Visa •• 1234` |
| `KFC` | `PKR 1,399 with Meezan Bank` |

The words depend on the phone's language, so the parser looks for **a number next to a currency**, not for words. The
shop is the title. The card is what is left of the text without the amount; the same card always leaves the same text.

A `$` can be several currencies: one the user has an account in wins.

## A place for the banks

`PaymentSource` is one app that reports payments: its packages and `parse(title, text)`. To add a bank, write a class and
put it in `PaymentSources.all`; the listener, the list, the notification and the form need no change.

- `PaymentText` has the shared parts: money in a text, the last four digits, words for a refund and a refusal.
- **A payment reported twice** (the bank and Wallet, or the same notification again): the same amount in the same
  currency from *different* sources within 15 minutes is one payment, and so is an identical text from one source within
  a minute. A real second coffee for the same price from one source is a second payment.
- Bank texts often have the balance too. That is why each bank has its own parser instead of the common one.

## How it is built

- **No change to the database**, so it does not collide with the two branches that both add version 9. Suggestions are a
  small JSON file in the app's private storage: they are not records, and no backup needs them. What was learned (card →
  account, shop → category) is in `app_setting`, so it travels with the accounts it points to.
- `data/capture/PaymentNotificationListener` (a `NotificationListenerService`) → `PaymentInbox` → the notification.
- `TransactionNew(suggestionId = …)` opens the prefilled form. After the save the inbox drops the suggestion and learns.
- "Delete all data" also empties the inbox.
- With the app lock on, the notification shows on the lock screen without the shop and the amount.

## Left to check on a phone

A real Wallet notification: whether it matches the table, and what a refund and a refusal look like.
