# What Claude can do in Finora

Claude and other assistants reach Finora by MCP, with eight tools. Three read, five suggest. Nothing they suggest is written until you say yes in the app.

**A new or changed feature of the app belongs here too:** in a tool, or in the list of what is left out, with the reason. [How to add it](#adding-something).

## What is covered

| In the app | Tool |
|---|---|
| Names of accounts, people, categories, tags and open events; today's date | `context` |
| Searching and filtering transactions, details of a record, an event with who owes whom, what waits for a yes | `find` |
| Balances, who owes whom; totals by category, month, account, person or tag | `summary` |
| Expense, income: account, category, date, note, tags | `save_transaction` |
| A split bill: equally, by parts, by percent, by amounts, or from a receipt by who had what | `save_transaction` with `split` |
| Paid from several accounts | `paid_from` |
| Somebody else paid, and I owe my part; correcting who paid | `paid_by` |
| **Debt transfer:** somebody paid for me and others, I pay all of it back, the others owe me | `paid_by`, `split` and `debt_transfer` |
| My purchase in an event | `event` |
| Transfer between accounts, also with a change of currency | `save_transfer` |
| Lent, borrowed, paid back | `save_transfer`: a person is an account |
| Paid back within an event | `save_transfer` with `event` |
| Event: create, rename, add and remove people, what others paid, who had what | `save_event` |
| Splitting an event into debts, taking that back, fewest payments | `save_event` with `to_debts`, `fewest_transfers` |
| Accounts and people: create, rename, archive; an account's type and first balance | `save_setup` |
| Categories, also inside another one, and tags | `save_setup` |
| Recurring expenses and incomes: create, change, pause, skip the next one | `save_setup` |
| Deleting any of these; withdrawing a suggestion | `delete` |

A change works like a new one: the `id` from `find`, and only what is different.

## What is left out

| What | Why |
|---|---|
| Icons, colours, the order of lists, theme and other settings | A tap in the app is quicker, and every conversation would pay for the description |
| Backup, restore, CSV, deleting everything, the lock | One mistake there costs all the data |
| Suggestions from Google Pay | They have their own yes in the app |
| Questions friends send about debts | They are encrypted for your phone, the server can't read them |
| The currency of an account, the accounts of a transfer that exists | The app doesn't change the first. For the second: delete the transfer and add another |
| Transactions older than a year | They stay on the phone. Balances still count them |
| One total over several currencies | The phone doesn't send its rates. Totals come by currency |

## Adding something

The descriptions of all tools go into every conversation, whether Finora is needed there or not. That is why there are few of them, and a test fails when there are more than
eight or when they grow over 8,000 characters (about 2,200 tokens now).

1. **Look whether it works already.** A new kind of record on the phone is often an old one here, with other words in the answer.
2. **Prefer a parameter of an existing tool to a new tool.** Leave its description out if the name says it. What only matters in a rare case goes into the answer: a refusal
   that says what to do instead costs nothing until it happens.
3. **What the phone has to know** goes into `src/finora_server/contract/`: `extract.py` is what the phone sends for reading, `suggestion.py` what it gets to write. New fields are
   optional, because an older app doesn't know them. Then `uv run scripts/make_schemas.py`.
4. **The words** are in `domains/assistants`: reading in `records/`, suggesting in `suggestions/`. The parameters are in `interfaces/mcp/server.py`.
5. **A test** in `tests/interfaces/test_mcp.py` calls the tool as Claude does, and looks at the answer and at what arrives on the phone.
6. **The table above.**
7. **Try it with a real Claude,** the smallest too: what is clear to a test isn't always clear to a model.

### With a real Claude

It takes a little of your own quota, and leaves nothing in Claude's settings. With [the demo](../README.md#try-it-in-a-minute) running, from `server/`:

```bash
echo "Vadym paid 90 for me and Denys at the bar, half each. I pay Vadym back for both." |
  claude -p --model haiku --strict-mcp-config --mcp-config demo/claude.json --setting-sources "" --no-session-persistence \
    --tools "" --allowedTools mcp__finora --output-format stream-json --verbose
```

`--strict-mcp-config` leaves out the servers you have, `--setting-sources ""` your settings and instructions, `--tools ""` everything but Finora. For a picture of a receipt give it
`--tools Read` and allow `Read` as well. The output has each call with its answer. Look at what waits for a yes, not only at what Claude says about it: in the first tests
it once told the user one thing and suggested another.
