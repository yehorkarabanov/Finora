"""The page inside Telegram. `/` is empty and the same for everybody; its script asks for the rest with what [door] wants to see, and
htmx puts the answers in their places. So every sum and every rule is here on the server, and the page only shows them.
"""

from http import HTTPStatus
from typing import Final

from fastapi import APIRouter, Request
from fastapi.responses import HTMLResponse
from starlette.exceptions import HTTPException

from finora_server.contract.event import Paid, Purchase
from finora_server.domains.guests import service as guests
from finora_server.domains.guests import taking_part
from finora_server.domains.guests.taking_part import View
from finora_server.infrastructure.i18n import current_language
from finora_server.infrastructure.i18n import gettext as _
from finora_server.interfaces.miniapp.door import OwnView
from finora_server.interfaces.miniapp.forms import PaymentForm, PurchaseForm, WrongFormError
from finora_server.interfaces.miniapp.shown import Line, Shown
from finora_server.interfaces.web.dependencies import Ctx
from finora_server.interfaces.web.templating import open_templates

PACKAGE: Final = "finora_server.interfaces.miniapp"
SCRIPT: Final = "https://telegram.org/js/telegram-web-app.js"
"""Telegram wants its script to be loaded from there: it goes with the apps, which change."""
POLICY: Final = (
    "default-src 'none'; script-src 'self' https://telegram.org; style-src 'self'; font-src 'self'; img-src 'self'; "
    "connect-src 'self'; form-action 'none'; base-uri 'none'; frame-ancestors https://web.telegram.org"
)
NEWEST: Final = 50
"""Purchases on the page until somebody asks for the others."""

templates = open_templates(PACKAGE)
router = APIRouter()


def page(request: Request, name: str, status: int = HTTPStatus.OK, **values: object) -> HTMLResponse:
    headers = {"Content-Security-Policy": POLICY, "Content-Language": current_language()}
    return templates.TemplateResponse(request, name, values, status, headers)


def event_page(request: Request, view: View, said: str = "", *, everything: bool = False) -> HTMLResponse:
    shown = Shown(view)
    purchases = shown.purchases()
    return page(
        request,
        "event.html",
        shown=shown,
        purchases=purchases if everything else purchases[:NEWEST],
        more=0 if everything else max(0, len(purchases) - NEWEST),
        form=PurchaseForm.empty(view),
        said=said,
    )


@router.get("/")
async def shell(request: Request) -> HTMLResponse:
    return page(request, "shell.html", script=SCRIPT)


@router.get("/event")
async def event(request: Request, view: OwnView, everything: bool = False) -> HTMLResponse:  # noqa: FBT001, FBT002 - in the address
    return event_page(request, view, everything=everything)


# Purchases.


@router.get("/event/purchases/{entry_id}")
async def purchase(request: Request, view: OwnView, entry_id: str) -> HTMLResponse:
    shown, found = Shown(view), _purchase(view, entry_id)
    return page(request, "purchase.html", line=shown.purchase(found), shares=shown.shares(found))


@router.get("/event/purchases/{entry_id}/form")
async def purchase_form(request: Request, view: OwnView, entry_id: str) -> HTMLResponse:
    found = _purchase(view, entry_id)
    return page(request, "purchase_form.html", shown=Shown(view), form=PurchaseForm.of(view, found), is_new=False)


@router.post("/event/purchases")
async def save_purchase(request: Request, ctx: Ctx, view: OwnView) -> HTMLResponse:
    async with request.form() as sent:
        new = PurchaseForm.sent(view, sent).read(view)
    await taking_part.buy(ctx, view, new)
    after = await taking_part.view_of(ctx, view.seat)
    return event_page(request, after, _said_of(after, new.id))


@router.post("/event/purchases/shares")
async def shares(request: Request, view: OwnView) -> HTMLResponse:
    """Who pays how much, while it is being filled in. What is wrong then isn't a mistake yet, so it is only said."""
    async with request.form() as sent:
        form = PurchaseForm.sent(view, sent)
    try:
        return page(request, "shares.html", text=form.each(view), is_wrong=False)
    except WrongFormError as error:
        return page(request, "shares.html", text=error.text, is_wrong=True)


# Money paid back.


@router.get("/event/payments/{entry_id}")
async def payment(request: Request, view: OwnView, entry_id: str) -> HTMLResponse:
    found = view.event.payments.get(entry_id)
    if found is None or found.removed:
        raise HTTPException(HTTPStatus.NOT_FOUND)
    return page(request, "payment.html", line=Shown(view).payment(found))


@router.get("/event/payment-form")
async def payment_form(request: Request, view: OwnView, who: str = "", currency: str = "") -> HTMLResponse:
    return page(request, "payment_form.html", shown=Shown(view), form=PaymentForm.about(view, who, currency))


@router.post("/event/payments")
async def save_payment(request: Request, ctx: Ctx, view: OwnView) -> HTMLResponse:
    async with request.form() as sent:
        new = PaymentForm.sent(sent).read(view)
    await taking_part.pay_back(ctx, view, new)
    after = await taking_part.view_of(ctx, view.seat)
    return event_page(request, after, _said_of(after, new.id))


# Taking back, and leaving.


@router.delete("/event/entries/{entry_id}")
async def take_back(request: Request, ctx: Ctx, view: OwnView, entry_id: str) -> HTMLResponse:
    entry = await taking_part.take_back(ctx, view, entry_id)
    said = "" if entry is None else _("Deleted: %(what)s", what=_in_words(_line(view, entry)))
    return event_page(request, await taking_part.view_of(ctx, view.seat), said)


@router.post("/event/leave")
async def leave(request: Request, ctx: Ctx, view: OwnView) -> HTMLResponse:
    await guests.leave(ctx, view.seat)
    return page(request, "left.html", text=_("You have left “%(event)s”.", event=Shown(view).name))


def _purchase(view: View, entry_id: str) -> Purchase:
    found = view.event.purchases.get(entry_id)
    if found is None or found.removed:
        raise HTTPException(HTTPStatus.NOT_FOUND)
    return found


def _line(view: View, entry: Purchase | Paid) -> Line:
    return Shown(view).payment(entry) if isinstance(entry, Paid) else Shown(view).purchase(entry)


def _said_of(view: View, entry_id: str) -> str:
    entry = next(e for e in view.entries() if e.id == entry_id)
    return _("Saved: %(what)s", what=_in_words(_line(view, entry)))


def _in_words(line: Line) -> str:
    return f"{line.title} · {line.amount}"
