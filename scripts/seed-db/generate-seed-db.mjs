// Generates a large, realistic Finora backup database for UI testing.
//
//   node scripts/seed-db/generate-seed-db.mjs [outPath] [years] [--v3]
//
// Defaults: scripts/seed-db/out/Finora-backup-large.db, 3 years of history. The file matches the newest
// Room schema (tables from app/schemas/..., user_version, room_master_table identity hash), so it can be
// restored through More > Data > Import. Deterministic: same output every run on the same day.
//
// --v3 writes schema version 3, without shared expenses and events, to Finora-backup-v3.db. The performance
// checkpoints need it: their old builds can't open a newer file.
//
// Debts (#112), printed with their balances at the end; each one is there to try something:
//   Denys      open, used most: first in the pickers; type "Денис" to find him
//   Anna       open, part of it written off; Vadym: I owe him, and his is the latest expense, so a new
//              expense must still start with another account; Client: owes for an income
//   Olga       in EUR, so the sums of the Debts title are converted ("≈"); type "Ольга"
//   Igor       created by hand, nothing recorded: stays in the list at 0
//   Max, Саша, Юлия, Boyko   settled; type "Sasha" to find Саша. Max has a schedule that fires in 3 days
//              and brings him back. Boyko is in BGN, which has no rate: any new transaction on his
//              account hides the sums of the title
//   Old roommate   archived; "Petro debt" is an old-style account of the type Other: switch it to Debt
//
// Shared expenses (#113), all in the last two weeks unless noted:
//   Dinner for three        180 in equal parts: 60 is mine, 60 went to Denys and to Anna
//   Party groceries         100, Anna's 30 typed by hand, the rest in halves; change the total to see "!"
//   Taxi from the airport   50 in three parts: the 2 cents that don't divide are mine
//   Weekend house           400 as 1/2, 25 % and the rest
//   Headphones for Denys    nothing in it is mine
//   Bowling                 Vadym paid 90 for three: an ordinary expense of 30, nothing is split
//   Museum in Berlin        paid in USD, Olga's part is in EUR at the saved rate; Souvenirs: her EUR typed
//   Hotel in Warsaw         paid in PLN, Denys's part is in USD
//   Moving van              600 days old, with the archived roommate; repeat it: he is not offered
//
// Payments from several accounts, each one row in the list; filter by one of the accounts to see its part:
//   Flat rent               1000: 750 from Main card and a quarter from Savings; Denys owes 250 of it
//   Ski trip                600: 300 each from Main card and Cash wallet; Anna's 400 don't fit on the first
//                           account, so 100 of them are written on the second
//   Train to Prague         90 USD from Main card, a third of it taken from Euro account at the saved rate
//   Dinner in Vienna        67 EUR, half each from Euro account and Main card (USD), in three with Denys and Anna:
//                           a part of Anna's debt is written on the card, in another currency than the bill
//
// Events (#114):
//   New Year                nothing is split: my groceries, Vadym's pizza (not for Denys), and fireworks by Kate, who
//                           has no debt yet and no category, so the split asks for one
//   Weekend in the mountains   partly split: the house (the shared expense above) and Denys's fuel are, Anna's lift
//                           passes in EUR are not
//   Gift for Anna           everything is split; one part of it was only mine
//   Concert                 everything is split; Anna has paid her part back, Denys hasn't
import { DatabaseSync } from 'node:sqlite';
import { readFileSync, readdirSync, mkdirSync, rmSync, existsSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const args = process.argv.slice(2).filter((a) => a !== '--v3');
const V3 = process.argv.includes('--v3');
const outPath = resolve(args[0] ?? `${root}/scripts/seed-db/out/Finora-backup-${V3 ? 'v3' : 'large'}.db`);
const YEARS = Number(args[1] ?? 3);
const SCHEMAS = `${root}/app/schemas/com.yehor.finora.data.db.FinoraDatabase`;
const VERSION = V3 ? 3 : Math.max(...readdirSync(SCHEMAS).map((f) => parseInt(f, 10)));
const SCHEMA = JSON.parse(readFileSync(`${SCHEMAS}/${VERSION}.json`, 'utf8')).database;

// ---- deterministic PRNG -------------------------------------------------------------------
let seed = 20261112;
const rnd = () => { seed = (seed + 0x6D2B79F5) | 0; let t = Math.imul(seed ^ (seed >>> 15), 1 | seed); t ^= t + Math.imul(t ^ (t >>> 7), 61 | t); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
const int = (a, b) => a + Math.floor(rnd() * (b - a + 1));
const pick = (arr) => arr[Math.floor(rnd() * arr.length)];
const chance = (p) => rnd() < p;
// log-normal-ish amount in major units, centred on `mid`
const amount = (mid, spread = 0.7) => Math.max(1, mid * Math.exp((rnd() + rnd() + rnd() - 1.5) * spread * 2));

// ---- create file --------------------------------------------------------------------------
mkdirSync(dirname(outPath), { recursive: true });
for (const f of [outPath, `${outPath}-wal`, `${outPath}-shm`]) if (existsSync(f)) rmSync(f);
const db = new DatabaseSync(outPath);
db.exec('PRAGMA journal_mode = DELETE; PRAGMA foreign_keys = ON;');
for (const e of SCHEMA.entities) {
  db.exec(e.createSql.replaceAll('${TABLE_NAME}', e.tableName));
  for (const i of e.indices ?? []) db.exec(i.createSql.replaceAll('${TABLE_NAME}', e.tableName));
}
for (const q of SCHEMA.setupQueries) db.exec(q);
db.exec(`PRAGMA user_version = ${SCHEMA.version}`);

const run = (sql, ...p) => db.prepare(sql).run(...p).lastInsertRowid;
const NOW = Date.now();
db.exec('BEGIN');

// ---- currencies (parsed from CurrencyRegistry.kt) ------------------------------------------
const reg = readFileSync(`${root}/app/src/main/java/com/yehor/finora/domain/money/CurrencyRegistry.kt`, 'utf8');
const currencies = [...reg.matchAll(/Entry\("([A-Z]{3})", (\d), "([^"]*)", "([^"]*)"\)/g)].map((m) => ({ code: m[1], scale: +m[2], symbol: m[3], name: m[4] }));
if (currencies.length < 100) throw new Error('currency parse failed');
for (const c of currencies) run('INSERT INTO currency VALUES (?,?,?,?)', c.code, c.scale, c.symbol, c.name);
const scaleOf = Object.fromEntries(currencies.map((c) => [c.code, c.scale]));

// ---- categories (mirror of DefaultCategories.kt) -------------------------------------------
const C = { RED: 0xFFDC2626, ORANGE: 0xFFEA6A0C, AMBER: 0xFFD97706, GREEN: 0xFF16A34A, TEAL: 0xFF0D9488, BLUE: 0xFF2563EB, INDIGO: 0xFF4F46E5, PURPLE: 0xFF9C3FE0, PINK: 0xFFDB2777, BROWN: 0xFF8D5B3A, GREY: 0xFF71717A };
const defaults = {
  EXPENSE: [['Food', 'restaurant', C.ORANGE, [['Groceries', 'groceries', C.ORANGE], ['Restaurants & Cafes', 'coffee', C.ORANGE], ['Fast Food', 'fast_food', C.ORANGE], ['Delivery', 'delivery', C.ORANGE]]], ['Housing', 'home', C.BROWN, [['Rent', 'rent', C.BROWN], ['Utilities', 'utilities', C.BROWN], ['Maintenance', 'repairs', C.BROWN]]], ['Transport', 'car', C.BLUE, [['Public Transport', 'bus', C.BLUE], ['Taxi', 'taxi', C.BLUE], ['Fuel', 'fuel', C.BLUE], ['Parking', 'parking', C.BLUE]]], ['Phone & Internet', 'phone', C.INDIGO, [['Mobile', 'phone', C.INDIGO], ['Internet', 'internet', C.INDIGO]]], ['Shopping', 'shopping', C.PINK, [['Clothing', 'clothing', C.PINK], ['Electronics', 'electronics', C.PINK], ['Household', 'furniture', C.PINK]]], ['Health', 'health', C.RED, [['Pharmacy', 'pharmacy', C.RED], ['Doctor', 'doctor', C.RED], ['Insurance', 'insurance', C.RED]]], ['Personal Care', 'beauty', C.PINK, [['Haircut', 'haircut', C.PINK], ['Hygiene', 'hygiene', C.PINK]]], ['Entertainment', 'entertainment', C.PURPLE, [['Games', 'games', C.PURPLE], ['Events', 'tickets', C.PURPLE], ['Sports & Fitness', 'fitness', C.PURPLE]]], ['Education', 'school', C.BLUE, [['Courses', 'courses', C.BLUE], ['Books', 'books', C.BLUE]]], ['Travel', 'travel', C.TEAL, [['Flights', 'flight', C.TEAL], ['Accommodation', 'hotel', C.TEAL]]], ['Gifts & Donations', 'gift', C.PINK, [['Gifts', 'gift', C.PINK], ['Charity', 'charity', C.PINK]]], ['Subscriptions', 'subscriptions', C.INDIGO], ['Fees & Charges', 'fees', C.GREY, [['Bank Fees', 'fees', C.GREY], ['Taxes', 'taxes', C.GREY]]], ['Other', 'other', C.GREY]],
  INCOME: [['Salary', 'salary', C.GREEN], ['Bonus', 'bonus', C.GREEN], ['Freelance', 'freelance', C.TEAL], ['Investment Income', 'dividends', C.GREEN], ['Gifts', 'gift', C.PINK], ['Refunds', 'refund', C.AMBER], ['Other', 'other', C.GREY]],
  TRANSFER: [['Own Account Transfer', 'transfer', C.BLUE], ['Currency Exchange', 'exchange', C.TEAL], ['Savings Transfer', 'savings', C.GREEN], ['Investment Deposit', 'investments', C.INDIGO], ['Other', 'other', C.GREY]],
};
const cat = {}; // "TYPE:Name" -> id
for (const [type, list] of Object.entries(defaults)) {
  for (const [name, icon, color, kids = []] of list) {
    const pid = run('INSERT INTO category (name,icon,color,type,parent_id,created_at) VALUES (?,?,?,?,NULL,?)', name, icon, color, type, NOW);
    cat[`${type}:${name}`] = Number(pid);
    for (const [kn, ki, kc] of kids) cat[`${type}:${kn}`] = Number(run('INSERT INTO category (name,icon,color,type,parent_id,created_at) VALUES (?,?,?,?,?,?)', kn, ki, kc, type, pid, NOW));
  }
}
if (!V3) {
  // Keys of DefaultCategories.kt, in the same order: the app translates the names by them.
  const src = readFileSync(`${root}/app/src/main/java/com/yehor/finora/domain/category/DefaultCategories.kt`, 'utf8');
  const keys = [...src.matchAll(/DefaultCategory\(\s*"([a-z_]+)", "([^"]+)"/g)];
  const rows = db.prepare('SELECT id, name FROM category ORDER BY id').all();
  if (keys.length !== rows.length || rows.some((c, i) => c.name !== keys[i][2])) throw new Error('categories differ from DefaultCategories.kt');
  rows.forEach((c, i) => run('UPDATE category SET seed_key = ? WHERE id = ?', keys[i][1], c.id));
}
// a few extra user categories, incl. a 3-level chain (max depth allowed)
const extra = (name, icon, color, type, parent) => (cat[`${type}:${name}`] = Number(run('INSERT INTO category (name,icon,color,type,parent_id,created_at) VALUES (?,?,?,?,?,?)', name, icon, color, type, parent ?? null, NOW)));
extra('Coffee beans', 'coffee', C.ORANGE, 'EXPENSE', cat['EXPENSE:Restaurants & Cafes']);
extra('Pets', 'other', C.AMBER, 'EXPENSE', null);

// ---- accounts -----------------------------------------------------------------------------
const HISTORY_START = (() => { const d = new Date(NOW); d.setFullYear(d.getFullYear() - YEARS); d.setDate(1); d.setHours(9, 0, 0, 0); return d.getTime(); })();
const acctDefs = [
  // name, ccy, type, icon, color, opening (major units), status
  ['Main card', 'USD', 'BANK', 'bank', C.BLUE, 4200, 'ACTIVE'],
  ['Cash wallet', 'USD', 'CASH', 'cash', C.GREEN, 350, 'ACTIVE'],
  ['Savings', 'USD', 'SAVINGS', 'savings', C.TEAL, 18000, 'ACTIVE'],
  ['Euro account', 'EUR', 'BANK', 'bank', C.INDIGO, 2600, 'ACTIVE'],
  ['Travel GBP', 'GBP', 'CASH', 'cash', C.PINK, 400, 'ACTIVE'],
  ['Broker', 'USD', 'INVESTMENT', 'investments', C.PURPLE, 9500, 'ACTIVE'],
  ['Zloty card', 'PLN', 'BANK', 'bank', C.ORANGE, 3000, 'ACTIVE'],
  ['Yen stash', 'JPY', 'CASH', 'cash', C.RED, 60000, 'ACTIVE'],
  ['Old credit card', 'USD', 'OTHER', 'bank', C.GREY, 150, 'ARCHIVED'],
];
const minor = (ccy, major) => Math.round(major * 10 ** scaleOf[ccy]);
const accounts = acctDefs.map(([name, ccy, type, icon, color, opening, status]) => {
  const id = Number(run('INSERT INTO account (name,currency_code,type,icon,color,description,status,created_at) VALUES (?,?,?,?,?,?,?,?)', name, ccy, type, icon, color, chance(0.3) ? `${name} - test data` : null, status, HISTORY_START));
  const op = run("INSERT INTO operation (type,occurred_at,category_id,description,opening_account_id,created_at,updated_at) VALUES ('OPENING_BALANCE',?,NULL,NULL,?,?,?)", HISTORY_START, id, HISTORY_START, HISTORY_START);
  run('INSERT INTO ledger_entry (operation_id,account_id,currency_code,amount_minor,occurred_at) VALUES (?,?,?,?,?)', op, id, ccy, minor(ccy, opening), HISTORY_START);
  return { id, name, ccy, status };
});
const byName = Object.fromEntries(accounts.map((a) => [a.name, a]));

// ---- tags ---------------------------------------------------------------------------------
const tagNames = ['vacation', 'work', 'family', 'gift', 'tax', 'online', 'impulse', 'health', 'car', 'kids', 'birthday', 'reimbursable'];
const tagColors = [C.RED, C.ORANGE, C.AMBER, C.GREEN, C.TEAL, C.BLUE, C.INDIGO, C.PURPLE, C.PINK, null];
const tags = tagNames.map((n, i) => Number(run('INSERT INTO tag (name,color,created_at) VALUES (?,?,?)', n, tagColors[i % tagColors.length], NOW)));

// ---- operations ---------------------------------------------------------------------------
const insOp = db.prepare('INSERT INTO operation (type,occurred_at,category_id,description,opening_account_id,created_at,updated_at) VALUES (?,?,?,?,NULL,?,?)');
const insEntry = db.prepare('INSERT INTO ledger_entry (operation_id,account_id,currency_code,amount_minor,occurred_at) VALUES (?,?,?,?,?)');
const insOpTag = db.prepare('INSERT OR IGNORE INTO operation_tag VALUES (?,?)');
let opCount = 0;
function addOp(type, at, categoryKey, desc, legs, tagChance = 0.18) {
  const id = Number(insOp.run(type, at, categoryKey ? cat[categoryKey] : null, desc, at, at).lastInsertRowid);
  for (const [acct, amt] of legs) insEntry.run(id, acct.id, acct.ccy, minor(acct.ccy, amt), at);
  if (chance(tagChance)) for (let i = int(1, 3); i > 0; i--) insOpTag.run(id, pick(tags));
  opCount++;
  return id;
}
const stamp = (day, h = int(7, 22), m = int(0, 59)) => { const d = new Date(day); d.setHours(h, m, int(0, 59), 0); return d.getTime(); };

const expenseSpec = [
  // [categoryName, weight, mid amount USD, [descriptions]]
  ['Groceries', 22, 38, ['Supermarket', 'Farmers market', 'Corner shop', 'Bakery', 'Costco run', 'Whole Foods']],
  ['Restaurants & Cafes', 14, 24, ['Lunch', 'Dinner out', 'Pizza', 'Sushi', 'Brunch', 'Burger place', 'Takeaway']],
  ['Coffee beans', 4, 16, ['Beans', 'Roastery']],
  ['Fuel', 6, 55, ['Gas station', 'Fuel']],
  ['Public Transport', 8, 6, ['Metro', 'Bus ticket', 'Monthly pass top-up', 'Tram']],
  ['Transport', 4, 22, ['Taxi', 'Ride share', 'Parking']],
  ['Clothing', 4, 70, ['Sneakers', 'Jacket', 'T-shirts', 'Jeans']],
  ['Electronics', 1.5, 160, ['Headphones', 'Cable & charger', 'Keyboard', 'Phone case']],
  ['Shopping', 5, 30, ['Amazon order', 'Home goods', 'Gift shop', 'Bookstore']],
  ['Entertainment', 6, 20, ['Cinema', 'Concert', 'Board games', 'Bowling', 'Museum']],
  ['Pharmacy', 3, 18, ['Pharmacy', 'Vitamins']],
  ['Health', 1.5, 90, ['Dentist', 'Doctor visit', 'Physio']],
  ['Utilities', 0, 0, []], // handled by recurring
  ['Pets', 2, 28, ['Pet food', 'Vet', 'Toys']],
  ['Fees & Charges', 1.5, 5, ['Bank fee', 'ATM fee', 'Card replacement']],
  ['Other', 3, 25, ['Misc', 'Something random', 'Laundry', 'Haircut']],
].filter((s) => s[1] > 0);
const totalW = expenseSpec.reduce((a, s) => a + s[1], 0);
const pickSpec = () => { let r = rnd() * totalW; for (const s of expenseSpec) { if ((r -= s[1]) < 0) return s; } return expenseSpec[0]; };
// expense accounts and their share + currency adjustment to the typical USD amount
const spendAccts = [[byName['Main card'], 55, 1], [byName['Cash wallet'], 20, 1], [byName['Euro account'], 10, 0.92], [byName['Zloty card'], 8, 4], [byName['Travel GBP'], 4, 0.8], [byName['Yen stash'], 3, 150]];
const spendW = spendAccts.reduce((a, s) => a + s[1], 0);
const pickSpend = () => { let r = rnd() * spendW; for (const s of spendAccts) { if ((r -= s[1]) < 0) return s; } return spendAccts[0]; };
const rounded = (ccy, v) => (scaleOf[ccy] === 0 ? Math.round(v) : Math.round(v * 100) / 100);

const dayMs = 86400000;
const firstDay = new Date(HISTORY_START).setHours(0, 0, 0, 0) + dayMs; // day after opening balances
const lastDay = new Date(NOW).setHours(0, 0, 0, 0);
for (let day = firstDay; day <= lastDay; day += dayMs) {
  const d = new Date(day);
  const dom = d.getDate();
  const weekend = d.getDay() === 0 || d.getDay() === 6;
  const todayCap = day === lastDay ? NOW - 60000 : Infinity;
  const clampAt = (t) => Math.min(t, todayCap);

  // daily expenses: 0-4, heavier on weekends
  for (let n = int(1, weekend ? 9 : 6); n > 0; n--) {
    const [name, , mid, descs] = pickSpec();
    const [acct, , factor] = pickSpend();
    const amt = rounded(acct.ccy, amount(mid * factor));
    addOp('EXPENSE', clampAt(stamp(day)), `EXPENSE:${name}`, chance(0.8) ? pick(descs) : null, [[acct, -amt]]);
  }
  // salary on the 1st (USD) and a smaller EUR freelance payment mid month
  if (dom === 15 && chance(0.7)) addOp('INCOME', clampAt(stamp(day, 14)), 'INCOME:Freelance', pick(['Logo project', 'Consulting', 'Website fix', 'Code review']), [[byName['Euro account'], rounded('EUR', amount(650, 0.5))]], 0.4);
  if (chance(0.03)) addOp('INCOME', clampAt(stamp(day)), `INCOME:${pick(['Gifts', 'Refunds', 'Other'])}`, pick(['Birthday money', 'Returned jacket', 'Sold old bike', 'Cashback']), [[pick([byName['Main card'], byName['Cash wallet']]), rounded('USD', amount(60, 0.8))]]);
  if (dom === 28 && chance(0.6)) addOp('INCOME', clampAt(stamp(day, 12)), 'INCOME:Investment Income', 'Dividends', [[byName['Broker'], rounded('USD', amount(90, 0.6))]], 0);

  // monthly bills (rent, salary and streaming come from the recurring schedules below)
  if (dom === 3) {
    addOp('EXPENSE', clampAt(stamp(day, 11)), 'EXPENSE:Utilities', 'Electricity & water', [[byName['Main card'], -rounded('USD', amount(95, 0.4))]], 0);
  }
  if (dom === 7) {
    addOp('EXPENSE', clampAt(stamp(day, 8)), 'EXPENSE:Subscriptions', 'Music', [[byName['Main card'], -10.99]], 0);
    addOp('EXPENSE', clampAt(stamp(day, 9)), 'EXPENSE:Subscriptions', 'Cloud storage', [[byName['Euro account'], -2.99]], 0);
  }
  // transfers
  if (dom === 2) addOp('TRANSFER', clampAt(stamp(day, 10, 30)), 'TRANSFER:Savings Transfer', 'Monthly savings', [[byName['Main card'], -800], [byName['Savings'], 800]], 0);
  if (dom === 5 && chance(0.5)) addOp('TRANSFER', clampAt(stamp(day, 13)), 'TRANSFER:Investment Deposit', null, [[byName['Main card'], -300], [byName['Broker'], 300]], 0);
  if (chance(0.04)) { const amt = pick([100, 150, 200, 300]); addOp('TRANSFER', clampAt(stamp(day)), 'TRANSFER:Own Account Transfer', 'ATM withdrawal', [[byName['Main card'], -amt], [byName['Cash wallet'], amt]], 0); }
  if (chance(0.015)) { // cross-currency exchange, rate ~0.92 EUR/USD
    const usd = pick([200, 300, 500]); addOp('TRANSFER', clampAt(stamp(day)), 'TRANSFER:Currency Exchange', 'USD to EUR', [[byName['Main card'], -usd], [byName['Euro account'], rounded('EUR', usd * 0.92)]], 0);
  }
  if (chance(0.006)) { const usd = pick([150, 250]); addOp('TRANSFER', clampAt(stamp(day)), 'TRANSFER:Currency Exchange', 'Trip money (PLN)', [[byName['Main card'], -usd], [byName['Zloty card'], rounded('PLN', usd * 4.0)]], 0); }
}

// ---- recurring schedules + generated occurrences ------------------------------------------
const toDay = (ms) => Math.floor(ms / dayMs);
const today = toDay(lastDay);
const sched = [
  // name, kind, acct, amount(major), category, unit, interval, status, tag
  ['Rent', 'EXPENSE', 'Main card', 1450, 'EXPENSE:Rent', 'MONTH', 1, 'ACTIVE'],
  ['Streaming', 'EXPENSE', 'Main card', 15.99, 'EXPENSE:Subscriptions', 'MONTH', 1, 'ACTIVE'],
  ['Gym', 'EXPENSE', 'Main card', 39, 'EXPENSE:Health', 'MONTH', 1, 'PAUSED'],
  ['Salary', 'INCOME', 'Main card', 5200, 'INCOME:Salary', 'MONTH', 1, 'ACTIVE'],
  ['Insurance', 'EXPENSE', 'Main card', 480, 'EXPENSE:Other', 'YEAR', 1, 'ACTIVE'],
  ['Weekly groceries', 'EXPENSE', 'Cash wallet', 60, 'EXPENSE:Groceries', 'WEEK', 1, 'ACTIVE'],
  ['Cleaner', 'EXPENSE', 'Main card', 70, 'EXPENSE:Other', 'WEEK', 2, 'ACTIVE'],
  ['Domain renewal', 'EXPENSE', 'Euro account', 14, 'EXPENSE:Subscriptions', 'YEAR', 1, 'ACTIVE'],
];
const startMs = HISTORY_START + 40 * dayMs;
for (const [name, kind, an, amt, ck, unit, n, status] of sched) {
  const a = byName[an];
  const start = toDay(startMs);
  const stepDays = { DAY: 1, WEEK: 7, MONTH: 30, YEAR: 365 }[unit] * n;
  // walk occurrences up to today (approximate calendar maths is fine for seed data)
  const dates = [];
  for (let d = start; d <= today; d += stepDays) dates.push(d);
  const next = dates.length ? dates[dates.length - 1] + stepDays : start;
  const sid = Number(run('INSERT INTO recurring_schedule (name,kind,account_id,amount_minor,category_id,unit,interval_count,start_date,end_date,next_date,status,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,NULL,?,?,?,?)', name, kind, a.id, minor(a.ccy, amt), cat[ck], unit, n, start, next, status, startMs, NOW));
  if (chance(0.5)) run('INSERT INTO recurring_schedule_tag VALUES (?,?)', sid, pick(tags));
  dates.forEach((d, i) => {
    const at = d * dayMs + 9 * 3600000;
    if (at > NOW) return;
    if (i % 9 === 8) { run("INSERT INTO recurring_occurrence (schedule_id,occurrence_date,status,operation_id,handled_at) VALUES (?,?,'SKIPPED',NULL,?)", sid, d, at); return; }
    const opId = Number(insOp.run(kind, at, cat[ck], name, at, at).lastInsertRowid);
    insEntry.run(opId, a.id, a.ccy, minor(a.ccy, kind === 'EXPENSE' ? -amt : amt), at);
    opCount++;
    run("INSERT INTO recurring_occurrence (schedule_id,occurrence_date,status,operation_id,handled_at) VALUES (?,?,'GENERATED',?,?)", sid, d, opId, at);
  });
}

// keep the cash wallet from drifting hugely negative: top up in a final fixup if needed
// (balances are not constrained by the app; this just keeps the UI sane). After the schedules, which bring
// the salary, and dated at the start, so that no recent month shows a huge income.
for (const a of accounts) {
  const bal = Number(db.prepare('SELECT COALESCE(SUM(amount_minor),0) s FROM ledger_entry WHERE account_id=?').get(a.id).s);
  if (bal < 0 && a.status === 'ACTIVE') {
    const topUp = Math.ceil(-bal / 10 ** scaleOf[a.ccy]) + minor(a.ccy, 2500) / 10 ** scaleOf[a.ccy];
    addOp('INCOME', firstDay, 'INCOME:Other', 'Balance top-up', [[a, topUp]], 0);
  }
}

// ---- debts --------------------------------------------------------------------------------
// After everything else, so the data above does not depend on them.
const PERSON_COLORS = [C.ORANGE, C.PINK, C.INDIGO, C.TEAL, C.GREEN, C.PURPLE, C.BLUE, C.AMBER, C.RED, C.BROWN, C.GREY, C.TEAL];
const debts = {}; // name -> { id, ccy, expected balance in major units }
function addDebt(name, ccy, expected, { type = 'DEBT', icon = 'person', status = 'ACTIVE', created = 90 } = {}) {
  const color = PERSON_COLORS[Object.keys(debts).length % PERSON_COLORS.length];
  const id = Number(run('INSERT INTO account (name,currency_code,type,icon,color,description,status,created_at) VALUES (?,?,?,?,?,NULL,?,?)', name, ccy, type, icon, color, status, NOW - created * dayMs));
  debts[name] = { id, ccy, expected };
}
const daysAgo = (n, h = 18) => Math.min(stamp(lastDay - n * dayMs, h, 0), NOW - 120000);
const card = byName['Main card'];
// Loans and repayments are transfers; a debt in another currency gets its own amount.
const lend = (to, ago, amt, desc = null, got = amt) => addOp('TRANSFER', daysAgo(ago), 'TRANSFER:Other', desc, [[card, -amt], [debts[to], got]], 0);
const repay = (from, ago, amt, desc = 'Paid back', got = amt) => addOp('TRANSFER', daysAgo(ago), 'TRANSFER:Other', desc, [[debts[from], -amt], [card, got]], 0);
const paidBy = (who, at, amt, category, desc) => addOp('EXPENSE', at, `EXPENSE:${category}`, desc, [[debts[who], -amt]], 0);

addDebt('Denys', 'USD', 35);
lend('Denys', 25, 60, 'Concert tickets'); lend('Denys', 12, 25, 'Taxi home'); repay('Denys', 8, 40); paidBy('Denys', daysAgo(4), 10, 'Restaurants & Cafes', 'Denys paid for lunch');
addDebt('Anna', 'USD', 120);
lend('Anna', 60, 140, 'Loan until payday'); paidBy('Anna', daysAgo(6), 20, 'Other', "Anna won't pay this back");
addDebt('Vadym', 'USD', -40);
addDebt('Client', 'USD', 500);
addOp('INCOME', daysAgo(10), 'INCOME:Freelance', 'Invoice, not paid yet', [[debts.Client, 500]], 0);
addDebt('Olga', 'EUR', 25);
lend('Olga', 15, 27.17, 'Lunch in Berlin', 25);
addDebt('Igor', 'USD', 0, { created: 2 });
for (const [name, ccy, rate] of [['Max', 'USD', 1], ['Саша', 'USD', 1], ['Юлия', 'PLN', 4], ['Boyko', 'BGN', 1.8]]) {
  addDebt(name, ccy, 0);
  lend(name, 40, 50, 'Loan', 50 * rate); repay(name, 20, 50 * rate, 'Paid back', 50);
}
addDebt('Old roommate', 'USD', 15, { status: 'ARCHIVED', created: 700 });
lend('Old roommate', 600, 15, 'Internet bill');
addDebt('Petro debt', 'USD', 50, { type: 'OTHER', icon: 'loan' });
lend('Petro debt', 30, 50, 'Old way of tracking a debt');
// A schedule keeps running on a settled debt. Epoch day of the local date, whatever the time zone.
const localToday = new Date(NOW);
const inThreeDays = toDay(Date.UTC(localToday.getFullYear(), localToday.getMonth(), localToday.getDate())) + 3;
run("INSERT INTO recurring_schedule (name,kind,account_id,amount_minor,category_id,unit,interval_count,start_date,end_date,next_date,status,created_at,updated_at) VALUES ('Family phone plan (Max pays)','EXPENSE',?,1000,?,'MONTH',1,?,NULL,?,'ACTIVE',?,?)", debts.Max.id, cat['EXPENSE:Mobile'], inThreeDays, inThreeDays, NOW, NOW);

// ---- shared expenses ----------------------------------------------------------------------
// The payer's entry is the whole bill and each person's entry is their part; `mine` counts as spending.
// The parts are written out here, and the checks below compare them with the bill.
if (!V3) {
  const insSplit = db.prepare('INSERT INTO expense_split (operation_id,my_share_minor,my_rule) VALUES (?,?,?)');
  const insShare = db.prepare('INSERT INTO expense_share (operation_id,account_id,share_minor,rule,rate,rate_date,position) VALUES (?,?,?,?,?,?,?)');
  // people: [name, part in the bill's currency, rule, { got: what the debt gets, rate }]
  const share = (payer, at, total, category, desc, [mine, myRule], people) => {
    const legs = people.map(([who, part, , other]) => [debts[who], other?.got ?? part]);
    const op = addOp('EXPENSE', at, `EXPENSE:${category}`, desc, [[payer, -total], ...legs], 0);
    insSplit.run(op, minor(payer.ccy, mine), myRule);
    people.forEach(([who, part, rule, other], i) => {
      const date = other?.rate ? new Date(at).toISOString().slice(0, 10) : null;
      insShare.run(op, debts[who].id, minor(payer.ccy, part), rule, other?.rate ?? null, date, i);
      debts[who].expected += other?.got ?? part;
    });
    return op;
  };
  const back = (who, ago, amt) => { debts[who].expected -= amt; return repay(who, ago, amt); };

  share(card, daysAgo(600, 12), 60, 'Transport', 'Moving van', [30, 'EQUAL'], [['Old roommate', 30, 'EQUAL']]);
  back('Old roommate', 590, 30);
  share(card, daysAgo(14, 13), 54.34, 'Events', 'Museum in Berlin', [27.17, 'EQUAL'], [['Olga', 27.17, 'EQUAL', { got: 25, rate: '0.92' }]]);
  share(card, daysAgo(13, 16), 30, 'Gifts', 'Souvenirs', [15, 'EQUAL'], [['Olga', 15, 'EQUAL', { got: 14 }]]);
  const house = share(card, daysAgo(9, 20), 400, 'Accommodation', 'Weekend house', [200, '1/2'], [['Anna', 100, '25%'], ['Denys', 100, 'EQUAL']]);
  share(byName['Zloty card'], daysAgo(7, 11), 400, 'Accommodation', 'Hotel in Warsaw', [200, 'EQUAL'], [['Denys', 200, 'EQUAL', { got: 50, rate: '0.25' }]]);
  share(card, daysAgo(5, 21), 50, 'Taxi', 'Taxi from the airport', [16.68, 'EQUAL'], [['Denys', 16.66, 'EQUAL'], ['Anna', 16.66, 'EQUAL']]);
  back('Denys', 4, 150);
  share(card, daysAgo(3, 17), 100, 'Groceries', 'Party groceries', [35, 'EQUAL'], [['Anna', 30, 'EXACT'], ['Denys', 35, 'EQUAL']]);
  share(card, daysAgo(2, 12), 79, 'Electronics', 'Headphones for Denys', [0, null], [['Denys', 79, 'EQUAL']]);
  paidBy('Vadym', daysAgo(2, 20), 30, 'Entertainment', 'Bowling, my part');
  debts.Vadym.expected -= 30;
  back('Anna', 2, 100);
  share(card, daysAgo(1, 20), 180, 'Restaurants & Cafes', 'Dinner for three', [60, 'EQUAL'], [['Denys', 60, 'EQUAL'], ['Anna', 60, 'EQUAL']]);

  // ---- events -----------------------------------------------------------------------------
  // EventParty.ME; a person is this plus their id.
  const PARTY = 2 ** 40;
  const event = (name, code, ago, people) => {
    const id = Number(run('INSERT INTO event (name,code,created_at) VALUES (?,?,?)', name, code, NOW - ago * dayMs));
    const person = Object.fromEntries(people.map((who, i) => [who, Number(run('INSERT INTO event_person (event_id,name,color,account_id,position) VALUES (?,?,?,?,?)',
      id, who, PERSON_COLORS[i], debts[who]?.id ?? null, i))]));
    return {
      mine: (op, onlyMine = 0) => run('INSERT INTO event_purchase (event_id,operation_id,only_mine) VALUES (?,?,?)', id, op, onlyMine),
      // Someone else's purchase; split: { mine, op, others: [[name, part]] } with the expense that has my part.
      theirs: (who, at, total, ccy, note, category, split) => {
        const purchase = run('INSERT INTO event_purchase (event_id,only_mine,payer_id,amount_minor,currency_code,occurred_at,note,category_id,my_share_minor,my_rule,expense_id) VALUES (?,0,?,?,?,?,?,?,?,?,?)',
          id, person[who], minor(ccy, total), ccy, at, note, category ? cat[`EXPENSE:${category}`] : null, split ? minor(ccy, split.mine) : null, split ? 'EQUAL' : null, split?.op ?? null);
        split?.others.forEach(([name, part], i) => run("INSERT INTO event_share (purchase_id,person_id,share_minor,rule,position) VALUES (?,?,?,'EQUAL',?)", purchase, person[name], minor(ccy, part), i));
      },
      // Who a purchase that isn't split is for, besides the payer; null is me. As SplitDraft.save writes it.
      plan: (note, payer, who) => run('UPDATE event_purchase SET plan=? WHERE event_id=? AND note=?',
        [payer, ...who.map((name) => `${PARTY + (name ? person[name] : 0)}\tEQUAL\t`)].join('\n'), id, note),
      paid: (op) => run('INSERT INTO event_transfer (operation_id,event_id,is_move) VALUES (?,?,0)', op, id),
    };
  };
  const newYear = event('New Year', 'k7m2', 1, ['Vadym', 'Anna', 'Denys', 'Kate']);
  newYear.mine(addOp('EXPENSE', daysAgo(1, 12), 'EXPENSE:Groceries', 'Supermarket: food, drinks', [[card, -300]], 0));
  newYear.theirs('Vadym', daysAgo(1, 21), 120, 'USD', 'Pizza', 'Delivery');
  newYear.plan('Pizza', 'EQUAL', [null, 'Anna', 'Kate']);
  newYear.theirs('Kate', daysAgo(0, 1), 45.5, 'USD', 'Fireworks', null);
  const trip = event('Weekend in the mountains', 'p4xe', 9, ['Denys', 'Anna']);
  trip.mine(house);
  const fuel = paidBy('Denys', daysAgo(9, 12), 20, 'Fuel', 'Fuel');
  debts.Denys.expected -= 20;
  trip.theirs('Denys', daysAgo(9, 12), 60, 'USD', 'Fuel', 'Fuel', { mine: 20, op: fuel, others: [['Denys', 20], ['Anna', 20]] });
  trip.theirs('Anna', daysAgo(8, 10), 90, 'EUR', 'Lift passes', 'Events');
  const gift = event('Gift for Anna', 'w9tc', 30, ['Denys', 'Vadym']);
  gift.mine(addOp('EXPENSE', daysAgo(29, 15), 'EXPENSE:Gifts', 'Wrapping paper', [[card, -6]], 0), 1);
  gift.theirs('Vadym', daysAgo(28, 15), 80, 'USD', 'Cake for the two of them', 'Gifts', { mine: 0, op: null, others: [['Vadym', 40], ['Denys', 40]] });
  const concert = event('Concert', 'h3tz', 20, ['Anna', 'Denys']);
  concert.mine(share(card, daysAgo(20, 18), 150, 'Events', 'Tickets', [50, 'EQUAL'], [['Anna', 50, 'EQUAL'], ['Denys', 50, 'EQUAL']]));
  concert.paid(back('Anna', 18, 50));
}

// ---- payments from several accounts --------------------------------------------------------
// One bill, an ordinary expense per account: the first account has the bill's currency, and its debts come first.
if (!V3) {
  const insPart = db.prepare('INSERT INTO payment_part (operation_id,payment_id,share_minor,rule,rate,rate_date,position) VALUES (?,?,?,?,?,?,?)');
  // parts: [account, part in the bill's currency, rule, { paid: in the account's currency, rate }, [[who, part of the debt,
  // { got: what the debt gets, rate, own: the part in the account's currency, when it isn't the bill's }], …]]
  const pay = (at, category, desc, debtRule, parts) => {
    const onDay = (rate) => (rate ? new Date(at).toISOString().slice(0, 10) : null);
    const main = parts[0][0];
    let payment;
    parts.forEach(([acc, part, rule, other, owed = []], i) => {
      const legs = owed.map(([who, amt, o]) => [debts[who], o?.got ?? amt]);
      const op = addOp('EXPENSE', at, `EXPENSE:${category}`, desc, [[acc, -(other?.paid ?? part)], ...legs], 0);
      payment ??= op;
      insPart.run(op, payment, minor(main.ccy, part), rule, other?.rate ?? null, onDay(other?.rate), i);
      if (owed.length === 0) return;
      run('INSERT INTO expense_split (operation_id,my_share_minor,my_rule) VALUES (?,?,?)', op, minor(acc.ccy, (other?.paid ?? part) - owed.reduce((s, [, amt, o]) => s + (o?.own ?? amt), 0)), 'EQUAL');
      owed.forEach(([who, amt, o], j) => {
        run('INSERT INTO expense_share (operation_id,account_id,share_minor,rule,rate,rate_date,position,bill_share_minor) VALUES (?,?,?,?,?,?,?,?)',
          op, debts[who].id, minor(acc.ccy, o?.own ?? amt), debtRule, o?.rate ?? null, onDay(o?.rate), j, o?.own ? minor(main.ccy, amt) : null);
        debts[who].expected += o?.got ?? amt;
      });
    });
  };
  pay(daysAgo(11, 18), 'Travel', 'Ski trip', 'EXACT', [[card, 300, 'EQUAL', null, [['Anna', 300]]], [byName['Cash wallet'], 300, '1/2', null, [['Anna', 100]]]]);
  pay(daysAgo(6, 8), 'Travel', 'Train to Prague', 'EQUAL', [[card, 60, 'EQUAL'], [byName['Euro account'], 30, '1/3', { paid: 27.6, rate: '0.92' }]]);
  const inUsd = '1.086957';
  pay(daysAgo(3, 20), 'Restaurants & Cafes', 'Dinner in Vienna', 'EQUAL', [
    [byName['Euro account'], 33.5, 'EQUAL', null, [['Denys', 22.33, { got: 24.27, rate: inUsd }], ['Anna', 11.17, { got: 12.14, rate: inUsd }]]],
    [card, 33.5, 'EQUAL', { paid: 36.41, rate: inUsd }, [['Anna', 11.16, { got: 12.13, rate: inUsd, own: 12.13 }]]],
  ]);
  pay(daysAgo(0, 7), 'Rent', 'Flat rent', '1/4', [[card, 750, 'EQUAL', null, [['Denys', 250]]], [byName['Savings'], 250, '1/4']]);
}

// The latest expense of all: a new one must not start with Vadym.
paidBy('Vadym', NOW - 30000, 40, 'Restaurants & Cafes', 'Vadym paid for dinner');

// ---- exchange rates + settings ------------------------------------------------------------
const iso = new Date(NOW).toISOString().slice(0, 10);
const rates = { EUR: '0.92', GBP: '0.79', PLN: '4.00', JPY: '151.5' };
for (const [q, r] of Object.entries(rates)) {
  run('INSERT INTO exchange_rate VALUES (?,?,?,?,?,?)', 'USD', q, r, 'seed', iso, NOW);
  run('INSERT INTO exchange_rate VALUES (?,?,?,?,?,?)', q, 'USD', (1 / Number(r)).toFixed(6).replace(/0+$/, ''), 'seed', iso, NOW);
}
run("INSERT INTO app_setting VALUES ('display_currency','USD',?)", NOW);

// The display order the app would give on an upgrade: by id, categories within their siblings.
if (!V3) db.exec(`
  UPDATE account SET position = (SELECT COUNT(*) FROM account a WHERE a.id < account.id);
  UPDATE category SET position = (SELECT COUNT(*) FROM category c WHERE c.type = category.type AND c.parent_id IS category.parent_id AND c.id < category.id);
`);

db.exec('COMMIT');

// ---- verify -------------------------------------------------------------------------------
const fk = db.prepare('PRAGMA foreign_key_check').all();
const qc = db.prepare('PRAGMA quick_check').get();
const bad = db.prepare(`
  SELECT 'type/category mismatch' w FROM operation o JOIN category c ON c.id=o.category_id WHERE c.type<>o.type
  UNION ALL SELECT 'occurred_at mismatch' FROM ledger_entry e JOIN operation o ON o.id=e.operation_id WHERE e.occurred_at<>o.occurred_at
  UNION ALL SELECT 'future op' FROM operation WHERE occurred_at > ${NOW}
  UNION ALL SELECT 'opening after entry' FROM operation o WHERE o.type='OPENING_BALANCE' AND EXISTS (SELECT 1 FROM ledger_entry e WHERE e.account_id=o.opening_account_id AND e.operation_id<>o.id AND e.occurred_at<o.occurred_at)
  UNION ALL SELECT 'transfer shape' FROM operation o LEFT JOIN ledger_entry e ON e.operation_id=o.id GROUP BY o.id HAVING o.type='TRANSFER' AND (COUNT(e.id)<>2 OR MIN(e.amount_minor)>=0 OR MAX(e.amount_minor)<=0)
  UNION ALL SELECT 'income not positive' FROM operation o JOIN ledger_entry e ON e.operation_id=o.id GROUP BY o.id HAVING o.type='INCOME' AND MIN(e.amount_minor)<=0
  UNION ALL SELECT 'expense without a payer' FROM operation o JOIN ledger_entry e ON e.operation_id=o.id GROUP BY o.id HAVING o.type='EXPENSE' AND MIN(e.amount_minor)>=0
`).all();
if (!V3) {
  // The very checks a restore runs, so the app accepts the file.
  const src = readFileSync(`${root}/app/src/main/java/com/yehor/finora/data/db/InvariantChecker.kt`, 'utf8');
  const checks = [...src.matchAll(/"([^"\n]+)" to """([\s\S]*?)"""/g)];
  if (checks.length < 30) throw new Error('invariant parse failed');
  for (const [, name, sql] of checks) for (const row of db.prepare(sql).all()) bad.push({ w: `${name}: ${Object.values(row)[0]}` });
}
const balanceOf = (id) => Number(db.prepare('SELECT COALESCE(SUM(amount_minor),0) s FROM ledger_entry WHERE account_id=?').get(id).s);
for (const [name, d] of Object.entries(debts)) if (balanceOf(d.id) !== minor(d.ccy, d.expected)) bad.push({ w: `balance of ${name}: ${balanceOf(d.id)}` });
const latest = db.prepare("SELECT e.account_id a FROM operation o JOIN ledger_entry e ON e.operation_id=o.id WHERE o.type IN ('INCOME','EXPENSE') ORDER BY o.occurred_at DESC, o.id DESC LIMIT 1").get().a;
if (Number(latest) !== debts.Vadym.id) bad.push({ w: "Vadym's expense is not the latest" });
if (fk.length || qc.quick_check !== 'ok' || bad.length) { console.error({ fk, qc, bad: bad.slice(0, 5) }); process.exit(1); }
db.exec('VACUUM');
const n = (t) => Number(db.prepare(`SELECT COUNT(*) c FROM ${t}`).get().c);
console.log(`Wrote ${outPath} (schema ${VERSION})`);
console.log(`  accounts ${n('account')}, categories ${n('category')}, tags ${n('tag')}, operations ${n('operation')}, ledger entries ${n('ledger_entry')}, schedules ${n('recurring_schedule')}, occurrences ${n('recurring_occurrence')}`);
console.log(`  debts: ${Object.entries(debts).map(([name, d]) => `${name} ${rounded(d.ccy, d.expected)} ${d.ccy}`).join(', ')}`);
if (!V3) console.log(`  payments from several accounts ${db.prepare('SELECT COUNT(DISTINCT payment_id) c FROM payment_part').get().c}, with ${n('payment_part')} parts`);
if (!V3) console.log(`  shared expenses ${n('expense_split')}, with ${n('expense_share')} shares; events ${n('event')} with ${n('event_purchase')} purchases`);
db.close();
