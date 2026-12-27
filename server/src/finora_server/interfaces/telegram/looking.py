"""What a guest can look at, also after the event is settled; and leaving it."""

from finora_server.domains.guests import service as guests
from finora_server.infrastructure.i18n import gettext as _
from finora_server.interfaces.telegram.chat import Chat, View, line, money, title_of
from finora_server.interfaces.telegram.steps import Looking

HISTORY = 15


async def menu(chat: Chat, view: View, before: str = "") -> int:
    """[before] is what just happened. Returns the message's number."""
    chat.remember(Looking(view.seat.ticket))
    buttons = [
        [view.button(_("My balance"), "balance"), view.button(_("Summary"), "summary")],
        [view.button(_("History"), "history")],
    ]
    if view.is_open:
        title = title_of(view.event)
        buttons = [[view.button(_("Add a purchase"), "buy")], [view.button(_("I paid somebody back"), "pay")], *buttons]
    else:
        title = _("“%(event)s” is settled. You can still look at it.", event=view.name)
    return await chat.send(before or title, buttons)


async def summary(chat: Chat, view: View) -> None:
    event = view.event
    lines = [title_of(event)]
    totals: dict[str, int] = {}
    for p in event.purchases.values():
        if not p.removed:
            totals[p.currency] = totals.get(p.currency, 0) + p.minor
    if totals:
        lines.append(_("Spent together") + ": " + ", ".join(money(event, m, c) for c, m in totals.items()))
    payments = [(c, p) for c, some in event.to_be_even().items() for p in some]
    if payments:
        lines += ["", _("To be even") + ":"]
        lines += [f"{event.name_of(p.payer)} → {event.name_of(p.receiver)}: {money(event, p.minor, c)}" for c, p in payments]
    else:
        lines.append(_("Everybody is even.") if totals else _("Nothing is spent yet."))
    await chat.send("\n".join(lines), view.back())


async def balance(chat: Chat, view: View) -> None:
    event, me = view.event, view.me
    lines: list[str] = []
    for currency in event.balances():
        bought = [p for p in event.purchases.values() if not p.removed and p.currency == currency]
        paid = sum(p.minor for p in bought if p.payer == me)
        had = sum(event.shares(p).get(me, 0) for p in bought)
        if paid or had:
            sums = {"paid": money(event, paid, currency), "had": money(event, had, currency)}
            lines.append(_("You paid %(paid)s and had %(had)s.", **sums))
    before = len(lines)
    for currency, payments in event.to_be_even().items():
        for p in payments:
            amount = money(event, p.minor, currency)
            if p.receiver == me:
                lines.append(_("You get %(amount)s from %(name)s", amount=amount, name=event.name_of(p.payer)))
            elif p.payer == me:
                lines.append(_("You give %(amount)s to %(name)s", amount=amount, name=event.name_of(p.receiver)))
    if len(lines) == before:
        lines.append(_("You are even with everybody."))
    await chat.send("\n".join(lines), view.back())


async def history(chat: Chat, view: View) -> None:
    entries = view.entries()[:HISTORY]
    text = "\n".join(line(view.event, e) for e in entries) or _("Nothing is spent yet.")
    buttons = [[view.button(_("Leave the event"), "leave")], *view.back()]
    if view.is_open and any(view.is_mine(e) for e in entries):
        buttons.insert(0, [view.button(_("Delete my last ones"), "wrong")])
    await chat.send(text, buttons)


async def ask_leave(chat: Chat, view: View) -> None:
    text = _("You will not see “%(event)s” any more. What you added stays. Leave?", event=view.name)
    await chat.send(text, [[view.button(_("Yes, leave"), "left")], *view.back()])


async def leave(chat: Chat, view: View) -> None:
    await guests.leave(chat.ctx, view.seat)
    chat.forget()
    await chat.send(_("You have left “%(event)s”.", event=view.name))


async def cancel(chat: Chat, view: View) -> None:
    await menu(chat, view, _("Cancelled."))
