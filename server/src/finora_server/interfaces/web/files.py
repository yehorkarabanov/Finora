"""Styles, scripts and fonts of the pages. A page has its own in the folder `static`, and those that all pages share are in the one here."""

from functools import cache
from hashlib import sha256
from importlib.resources import files
from pathlib import Path
from typing import Final, override

from fastapi import FastAPI
from fastapi.staticfiles import StaticFiles
from starlette.responses import Response
from starlette.types import Scope

SHARED: Final = "finora_server.interfaces.web"


class LastingFiles(StaticFiles):
    """A browser keeps them for good. When one changes, so does its address, see [asset]; a new font would get a new name."""

    @override
    async def get_response(self, path: str, scope: Scope) -> Response:
        response = await super().get_response(path, scope)
        response.headers["Cache-Control"] = "public, max-age=31536000, immutable"
        return response


def mount_files(app: FastAPI, package: str) -> None:
    for place, folder in _folders(package).items():
        app.mount(f"/{place}", LastingFiles(directory=folder))


@cache
def asset(package: str, name: str) -> str:
    """The address of [name], from where the pages of [package] begin."""
    place, folder = next((place, folder) for place, folder in _folders(package).items() if (folder / name).is_file())
    return f"{place}/{name}?v={sha256((folder / name).read_bytes()).hexdigest()[:10]}"


def _folders(package: str) -> dict[str, Path]:
    return {place: Path(str(files(owner))) / "static" for place, owner in (("static", package), ("shared", SHARED))}
