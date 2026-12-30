"""Settings: environment variables that start with FINORA_, or files with the same names in the secrets folder."""

import ipaddress
import os
from functools import cached_property
from pathlib import Path
from typing import Annotated, Literal
from urllib.parse import urlsplit

from pydantic import Field, SecretStr, field_validator, model_validator
from pydantic_settings import BaseSettings, NoDecode, SettingsConfigDict

from finora_server.infrastructure import crypto

type Network = ipaddress.IPv4Network | ipaddress.IPv6Network

SHORTEST_PASSWORD = 12
MB = 1024 * 1024
PUSH_HOSTS = ("fcm.googleapis.com", "updates.push.services.mozilla.com", "ntfy.sh")


def _secrets_folder() -> Path | None:
    folder = Path(os.environ.get("FINORA_SECRETS_DIR", "/run/secrets"))
    return folder if folder.is_dir() else None


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="FINORA_", extra="ignore", hide_input_in_errors=True)

    # Secrets.
    server_key: SecretStr
    """Encrypts the server's own records. 32 random bytes as base64url text."""
    server_key_previous: SecretStr | None = None
    """The key being replaced: everything it encrypted is encrypted again with the new one at the next start."""
    admin_password: SecretStr | None = None
    """Without it there is no admin page."""

    # Where it is reached.
    public_url: str = "http://localhost:8080"
    host: str = "127.0.0.1"
    port: int = 8080
    admin_port: int = 8081
    admin_public: bool = False
    """Puts the admin page on the public address as well, under /admin."""
    trusted_proxies: Annotated[list[Network], NoDecode] = Field(default_factory=list)
    """Networks of the proxy in front. Only from there the caller's address is taken from the header X-Forwarded-For."""

    # Where things are kept.
    data_dir: Path = Path("/data")
    """The folder with the server's one file."""
    status_dir: Path = Path("/status")
    """Where the machine's update script says how the last update went."""

    # What is switched on.
    registration: bool = True
    mcp: bool = True
    telegram_token: SecretStr | None = None
    telegram_api: str = "https://api.telegram.org"
    push_hosts: Annotated[list[str], NoDecode] = Field(default_factory=lambda: list(PUSH_HOSTS))
    """Whom the server may ask to wake a phone. The address comes from the phone, so without a list anybody could make the server call
    whatever they like. For a push service of one's own: this list and its name."""

    # Limits.
    max_waiting: int = 20
    waiting_days: int = 14
    registrations_per_day: int = 10
    app_per_minute: int = 120
    ai_per_minute: int = 120
    ai_suggestions_per_day: int = 200
    event_days: int = 180
    """How long an event stays after the last thing that was added to it."""

    log_level: Literal["DEBUG", "INFO", "WARNING", "ERROR"] = "INFO"

    @classmethod
    def load(cls) -> Settings:
        return cls(_secrets_dir=_secrets_folder())

    @model_validator(mode="before")
    @classmethod
    def _drop_empty(cls, values: dict[str, object]) -> dict[str, object]:
        """`FINORA_X=` in the .env is the same as nothing. Spaces and line breaks around a value came with the copying."""
        tidy = {name: value.strip() if isinstance(value, str) else value for name, value in values.items()}
        return {name: value for name, value in tidy.items() if value != ""}

    @field_validator("trusted_proxies", "push_hosts", mode="before")
    @classmethod
    def _split_list(cls, value: object) -> object:
        return [part.strip() for part in value.split(",") if part.strip()] if isinstance(value, str) else value

    @field_validator("server_key", "server_key_previous")
    @classmethod
    def _check_key(cls, value: SecretStr | None) -> SecretStr | None:
        if value is None:
            return None
        try:
            fits = len(crypto.from_text(value.get_secret_value())) == crypto.KEY_SIZE
        except ValueError:
            fits = False
        if not fits:
            raise ValueError("is not a key: it has to be 32 random bytes as base64url text, as server/deploy/install.sh makes it")
        return value

    @field_validator("public_url")
    @classmethod
    def _check_url(cls, value: str) -> str:
        parts = urlsplit(value)
        if parts.scheme not in ("http", "https") or parts.hostname is None or parts.path.strip("/") or parts.query:
            raise ValueError("has to look like https://finora.example.com, without a path")
        if parts.scheme == "http" and parts.hostname not in ("localhost", "127.0.0.1", "::1", "testserver"):
            raise ValueError("has to start with https://, or the keys would travel in the open")
        return value.rstrip("/")

    @model_validator(mode="after")
    def _check_rest(self) -> Settings:
        if self.admin_password is not None and len(self.admin_password) < SHORTEST_PASSWORD:
            raise ValueError(f"FINORA_ADMIN_PASSWORD needs at least {SHORTEST_PASSWORD} characters")
        return self

    @cached_property
    def key(self) -> bytes:
        return crypto.from_text(self.server_key.get_secret_value())

    @cached_property
    def previous_key(self) -> bytes | None:
        return None if self.server_key_previous is None else crypto.from_text(self.server_key_previous.get_secret_value())

    @property
    def database_path(self) -> Path:
        return self.data_dir / "finora.db"

    def records_size(self) -> int:
        """On the disk, with what SQLite has not put into its main file yet. 0 when there are none."""
        journal = self.database_path.with_name(f"{self.database_path.name}-wal")
        return sum(path.stat().st_size for path in (self.database_path, journal) if path.exists())

    @property
    def is_https(self) -> bool:
        return self.public_url.startswith("https://")
