"""The page as an application of its own, because its mistakes are said in words to a person, not in codes to a program."""

import logging
from http import HTTPStatus

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import Response
from starlette.exceptions import HTTPException

from finora_server.context import Context
from finora_server.domains.common.errors import RefusedError
from finora_server.infrastructure.database.engine import DatabaseAwayError
from finora_server.infrastructure.i18n import gettext as _
from finora_server.infrastructure.limits import TooManyError
from finora_server.interfaces.miniapp.door import ShutError
from finora_server.interfaces.miniapp.forms import WrongFormError
from finora_server.interfaces.miniapp.pages import PACKAGE, page, router
from finora_server.interfaces.web.errors import STATUS
from finora_server.interfaces.web.files import mount_files

log = logging.getLogger(__name__)


def create_mini_app(ctx: Context) -> FastAPI:
    app = FastAPI(title="Finora in Telegram", docs_url=None, redoc_url=None, openapi_url=None, max_body_size=64 * 1024)
    app.state.context = ctx
    app.include_router(router)
    mount_files(app, PACKAGE)
    _add_problems(app)
    return app


def _add_problems(app: FastAPI) -> None:
    def problem(request: Request, status: int, text: str) -> Response:
        return page(request, "problem.html", status, text=text)

    @app.exception_handler(ShutError)
    async def _shut(request: Request, error: ShutError) -> Response:
        return problem(request, error.status, _(error.text))

    @app.exception_handler(WrongFormError)
    async def _wrong_form(request: Request, error: WrongFormError) -> Response:
        return problem(request, HTTPStatus.UNPROCESSABLE_CONTENT, error.text)

    @app.exception_handler(TooManyError)
    async def _too_many(request: Request, _error: TooManyError) -> Response:
        return problem(request, HTTPStatus.TOO_MANY_REQUESTS, _("Too fast. Wait a minute."))

    @app.exception_handler(RefusedError)
    async def _refused(request: Request, error: RefusedError) -> Response:
        """The page doesn't offer what is refused here, so something has changed since it was opened."""
        return problem(request, STATUS[type(error)], _("Something has just changed. Close this and look again."))

    @app.exception_handler(HTTPException)
    async def _not_found(request: Request, error: HTTPException) -> Response:
        return problem(request, error.status_code, _("Something has just changed. Close this and look again."))

    async def trouble(request: Request, error: Exception) -> Response:
        log.warning("The page in Telegram couldn't answer: %s", type(error).__name__)
        return problem(request, HTTPStatus.SERVICE_UNAVAILABLE, _("Something went wrong. Try again a little later."))

    for kind in (RequestValidationError, DatabaseAwayError):
        app.add_exception_handler(kind, trouble)
