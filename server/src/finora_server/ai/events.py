"""Shared events: what others paid, and who had what."""

import re
from collections.abc import Callable, Mapping
from typing import Any

from finora_server.ai import render
from finora_server.ai.book import ME, Book, Id, Unclear, is_me
from finora_server.ai.drafting import (
    NOTE,
    Draft,
    NewPurchase,
    clean_name,
    named_currency,
    read_amount,
    read_parts,
    rule_of,
    share_out,
)
from finora_server.contract.suggestion import (
    EventData,
    EventPortion,
    PurchaseData,
    Ref,
    Target,
)
from finora_server.money import plain
from finora_server.split import is_equal
from finora_server.text import key_of, one_line


def event(book: Book, *, name: str, create: bool, rename: str, people: list[str], purchases: list[NewPurchase]) -> Draft:
    """What others paid, and who had what of anything in it."""
    found = None if create else book.event(name)
    if create and any(key_of(e.name) == key_of(name) for e in book.copy.events):
        raise Unclear("There is an event with this name already. Leave out `create`, or choose another name")
    present = {key_of(p.name): p.name for p in found.people} if found else {}
    added = {key_of(p): clean_name(p) for p in people if not is_me(p) and key_of(p) not in present}
    everybody = present | added
    fields: dict[str, Any] = {"add_people": list(added.values())} if added else {}
    lines = [f"new event {render.quoted(name)}" if create else f"e{found.id if found else ''} {render.quoted(name)}"]
    if create:
        fields["name"] = clean_name(name)
    elif rename.strip():
        fields["name"] = clean_name(rename)
        lines.append(f"new name {render.quoted(rename)}")
    if added:
        lines.append(f"add {', '.join(added.values())}")

    def person(text: str) -> str | None:
        if is_me(text):
            return None
        if key_of(text) in everybody:
            return everybody[key_of(text)]
        words = re.compile(rf"(?<!\w){re.escape(key_of(text))}(?!\w)")
        close = [n for k, n in everybody.items() if text.strip() and words.search(k)]
        if len(close) == 1:
            return close[0]
        raise Unclear(
            f'"{one_line(text, 40)}" is not in the event. There are: Me, {", ".join(everybody.values())}. Add somebody with `people`'
        )

    mine = {p.id: p for p in found.purchases} if found else {}
    if purchases:
        fields["purchases"] = [_purchase(book, given, mine, person, lines) for given in purchases]
    if not fields:
        raise Unclear("Nothing would change")
    title = f"{clean_name(name)}: " + ", ".join(
        filter(
            None,
            (
                "new event" if create else "",
                f"{len(added)} people" if added else "",
                f"{len(purchases)} purchases" if len(purchases) > 1 else "",
                f"{one_line(purchases[0].note or purchases[0].id or 'purchase', 60)}" if len(purchases) == 1 else "",
                "new name" if rename.strip() and not create else "",
            ),
        )
    )
    data = EventData(**fields)
    if found is None:
        return Draft("add", title, data, preview=lines)
    return Draft("change", title, data, Target(record="event", id=found.id, rev=found.rev), lines)


def _purchase(
    book: Book, given: NewPurchase, known: Mapping[int, Any], person: Callable[[str], str | None], lines: list[str]
) -> PurchaseData:
    fields: dict[str, Any] = {}
    if given.id.strip():
        number = Id.read(given.id)
        before = known.get(number.number) if number and number.kind == "p" else None
        if before is None:
            raise Unclear(f'The event has no purchase "{one_line(given.id, 20)}". Look with find(id=…)')
        if before.payer is None and (given.amount or given.payer or given.note is not None or given.date or given.category):
            raise Unclear(
                f"p{before.id} is the user's own expense t{before.transaction}: change it with save_transaction. Here only its split"
            )
        fields |= {"id": before.id, "rev": before.rev}
        currency, minor, payer = book.currency(before.currency), before.minor, None
        payer_id = before.payer
        head = f"p{before.id} {render.quoted(before.note)}"
    else:
        before, payer_id = None, None
        if not given.payer.strip() or is_me(given.payer):
            raise Unclear("Give the `payer`. What the user paid is an expense: save_transaction with `event`")
        if not given.amount.strip():
            raise Unclear("Give the `amount` of every purchase")
        currency, minor = named_currency(book, given.amount) or book.currency(book.copy.currency), 0
        payer = person(given.payer)
        head = "purchase"
    if given.amount.strip():
        currency = named_currency(book, given.amount) or currency
        minor = read_amount(book, given.amount, currency, "The event")
        fields |= {"minor": minor, "currency": currency.code}
    if given.payer.strip():
        payer = person(given.payer)
        if payer is None:
            raise Unclear("The user's own purchases are expenses: save_transaction with `event`")
        fields["payer"] = payer
    if given.date.strip() or before is None:
        fields["at"] = book.read_moment(given.date)
    if given.note is not None:
        fields["note"] = one_line(given.note, NOTE)
    if given.category.strip():
        chosen = book.category(given.category, "expense")
        fields["category"] = Ref(id=chosen.id, name=chosen.name)
    text = render.joined(
        head, f"{payer} paid" if payer else "", book.money(minor, currency.code), render.quoted(given.note or "")
    )
    if given.split:
        parts, what = read_parts(book, given.split, minor, currency, lambda n: person(n) or ME)
        payer_key = payer or (ME if payer_id is None else "")
        shares = share_out(minor, parts, payer_key, currency)
        equal = is_equal(parts)
        fields["portions"] = [
            EventPortion(person=None if who == ME else who, rule=rule_of(equal, share), what=what.get(who, []), preview=share)
            for who, share in shares.items()
        ]
        text += ": " + ", ".join(f"{'Me' if who == ME else who} {plain(share, currency)}" for who, share in shares.items())
    lines.append(text)
    return PurchaseData(**fields)
