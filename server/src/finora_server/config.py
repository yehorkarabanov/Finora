"""Settings: environment variables that start with FINORA_, or files with the same names in the secrets folder."""

import ipaddress
import os
from functools import cached_property
from pathlib import Path
from typing import Annotated, Literal
from urllib.parse import urlsplit

from pydantic import Field, SecretStr, field_validator, model_validator
from pydantic_settings import BaseSettings, NoDecode, SettingsConfigDict
from sqlalchemy import URL, make_url
from sqlalchemy.exc import ArgumentError

from finora_server import crypto

type Network = ipaddress.IPv4Network | ipaddress.IPv6Network


def _secrets_folder() -> Path | None:
    folder = Path(os.environ.get("FINORA_SECRETS_DIR", "/run/secrets"))
    return folder if folder.is_dir() else None


def _database_url(text: str) -> URL:
    """Never says in an error what was given: there is a password in it."""
    try:
        url = make_url(text.strip())
    except ArgumentError, ValueError:
        url = None
    if url is None or url.drivername not in {"postgres", "postgresql"} or not url.host or not url.database:
        raise ValueError("has to look like postgresql://user:password@host/database")
    url = url.set(drivername="postgresql+psycopg")
    if not _is_near(url.host or ""):
        if "sslmode" not in url.query:
            return url.update_query_dict({"sslmode": "require"})
        if url.query["sslmode"] not in {"require", "verify-ca", "verify-full"}:
            raise ValueError("needs sslmode=require or verify-full, or the password would travel in the open")
    return url


def _is_near(host: str) -> bool:
    """This machine, or another container on it: only those have names without a dot."""
    try:
        return ipaddress.ip_address(host).is_loopback
    except ValueError:
        return "." not in host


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
    """Networks of the proxy in front. Only from there the caller's address is taken from [client_ip_header]."""
    client_ip_header: str = "X-Forwarded-For"

    # Where things are kept.
    database_url: SecretStr | None = None
    """A PostgreSQL database for the server's own records. Without it they are in a file in [data_dir]."""
    data_dir: Path = Path("/data")
    status_dir: Path = Path("/status")
    """Where the machine's update script says how the last update went."""
    storage: Literal["folder", "s3"] = "folder"
    s3_endpoint: str | None = None
    s3_region: str = "auto"
    s3_bucket: str = ""
    s3_prefix: str = "finora"
    s3_access_key: SecretStr | None = None
    s3_secret_key: SecretStr | None = None

    # What is switched on.
    registration: bool = True
    mcp: bool = True
    telegram_token: SecretStr | None = None
    telegram_api: str = "https://api.telegram.org"

    # Limits.
    max_waiting: int = 20
    waiting_days: int = 14
    session_days: int = 90
    sign_in_per_hour: int = 20
    registrations_per_day: int = 3
    app_per_minute: int = 120
    ai_per_minute: int = 60
    ai_suggestions_per_day: int = 200
    max_copy_mb: int = 25
    max_user_mb: int = 100

    log_level: Literal["DEBUG", "INFO", "WARNING", "ERROR"] = "INFO"

    @classmethod
    def load(cls) -> Settings:
        return cls(_secrets_dir=_secrets_folder())  # pyright: ignore[reportCallIssue]

    @field_validator("trusted_proxies", mode="before")
    @classmethod
    def _split_networks(cls, value: object) -> object:
        return [part.strip() for part in value.split(",") if part.strip()] if isinstance(value, str) else value

    @field_validator("server_key", "server_key_previous")
    @classmethod
    def _check_key(cls, value: SecretStr | None) -> SecretStr | None:
        if value is None:
            return None
        try:
            fits = len(crypto.from_text(value.get_secret_value().strip())) == crypto.KEY_SIZE
        except ValueError:
            fits = False
        if not fits:
            raise ValueError("is not a key: it has to be 32 random bytes as base64url text, as server/deploy/install.sh makes it")
        return value

    @field_validator("database_url")
    @classmethod
    def _check_database(cls, value: SecretStr | None) -> SecretStr | None:
        if value is None or not value.get_secret_value().strip():
            return None
        _database_url(value.get_secret_value())
        return value

    @field_validator("public_url")
    @classmethod
    def _check_url(cls, value: str) -> str:
        parts = urlsplit(value)
        if parts.scheme not in ("http", "https") or not parts.hostname or parts.path.strip("/") or parts.query:
            raise ValueError("has to look like https://finora.example.com, without a path")
        if parts.scheme == "http" and parts.hostname not in ("localhost", "127.0.0.1", "::1", "testserver"):
            raise ValueError("has to start with https://, or the keys would travel in the open")
        return value.rstrip("/")

    @model_validator(mode="after")
    def _check_rest(self) -> Settings:
        if self.storage == "s3" and not (self.s3_bucket and self.s3_access_key and self.s3_secret_key):
            raise ValueError("FINORA_STORAGE=s3 needs FINORA_S3_BUCKET, FINORA_S3_ACCESS_KEY and FINORA_S3_SECRET_KEY")
        if self.admin_password and len(self.admin_password.get_secret_value().strip()) < 12:
            raise ValueError("FINORA_ADMIN_PASSWORD needs at least 12 characters")
        return self

    @cached_property
    def key(self) -> bytes:
        return crypto.from_text(self.server_key.get_secret_value().strip())

    @cached_property
    def previous_key(self) -> bytes | None:
        return crypto.from_text(self.server_key_previous.get_secret_value().strip()) if self.server_key_previous else None

    @cached_property
    def database(self) -> URL | None:
        return _database_url(self.database_url.get_secret_value()) if self.database_url else None

    @property
    def database_path(self) -> Path:
        return self.data_dir / "state.db"

    @property
    def where(self) -> URL | Path:
        """What to open the server's records by."""
        return self.database or self.database_path

    @property
    def cache_dir(self) -> Path:
        return self.data_dir / "cache"

    @property
    def is_https(self) -> bool:
        return self.public_url.startswith("https://")
