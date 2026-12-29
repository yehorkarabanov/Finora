"""Every mistake as an answer of one shape: `{"error": {"code": …, "message": …}}`. The app acts on the code."""

import logging
from http import HTTPStatus
from typing import Final

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException

from finora_server.domains.common import errors
from finora_server.infrastructure.database.engine import DatabaseAwayError
from finora_server.infrastructure.limits import TooManyError

log = logging.getLogger(__name__)

STATUS: Final[dict[type[errors.RefusedError], HTTPStatus]] = {
    errors.SignedOutError: HTTPStatus.UNAUTHORIZED,
    errors.NotAllowedError: HTTPStatus.FORBIDDEN,
    errors.NotFoundError: HTTPStatus.NOT_FOUND,
    errors.ConflictError: HTTPStatus.CONFLICT,
    errors.TooLargeError: HTTPStatus.CONTENT_TOO_LARGE,
    errors.InvalidError: HTTPStatus.UNPROCESSABLE_CONTENT,
    errors.FullError: HTTPStatus.TOO_MANY_REQUESTS,
    errors.UnavailableError: HTTPStatus.SERVICE_UNAVAILABLE,
}
CODES: Final = {HTTPStatus.NOT_FOUND: "not_found", HTTPStatus.CONTENT_TOO_LARGE: "too_large"}
"""Of what FastAPI refuses by itself."""


def error_response(status: int, code: str, message: str, headers: dict[str, str] | None = None, **more: object) -> JSONResponse:
    return JSONResponse({"error": {"code": code, "message": message, **more}}, status, headers)


def too_many(error: TooManyError) -> JSONResponse:
    wait = error.retry_after
    text = "Too many requests, try again later"
    return error_response(HTTPStatus.TOO_MANY_REQUESTS, "too_many", text, {"Retry-After": str(wait)}, retry_after=wait)


def add_error_handlers(app: FastAPI) -> None:
    @app.exception_handler(errors.RefusedError)
    async def _(_: Request, error: errors.RefusedError) -> JSONResponse:
        status = STATUS[type(error)]
        headers = {"WWW-Authenticate": "Bearer"} if status == HTTPStatus.UNAUTHORIZED else None
        return error_response(status, error.code, error.message, headers)

    @app.exception_handler(TooManyError)
    async def _(_: Request, error: TooManyError) -> JSONResponse:
        return too_many(error)

    @app.exception_handler(DatabaseAwayError)
    async def _(_: Request, _error: DatabaseAwayError) -> JSONResponse:
        log.warning("The records can't be read or written")
        return error_response(503, "database_away", "The server can't reach its records, try again later", {"Retry-After": "60"})

    @app.exception_handler(HTTPException)
    async def _(_: Request, error: HTTPException) -> JSONResponse:
        code = CODES.get(HTTPStatus(error.status_code), "refused")
        return error_response(error.status_code, code, str(error.detail))

    @app.exception_handler(RequestValidationError)
    async def _(_: Request, error: RequestValidationError) -> JSONResponse:
        # What was sent isn't repeated: it may be a secret in the wrong field.
        fields = [{"field": ".".join(str(part) for part in e["loc"][1:]), "message": e["msg"]} for e in error.errors()]
        return error_response(422, "invalid", "Something in the request doesn't fit", fields=fields)
