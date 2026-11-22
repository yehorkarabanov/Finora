"""NBP UAH->PLN mid rates (table A) with an on-disk cache."""
from __future__ import annotations

import http.client
import json
import os
import urllib.error
import urllib.request
from datetime import date, timedelta
from decimal import ROUND_HALF_EVEN, Decimal
from pathlib import Path
from typing import Callable, Iterable

URL = "https://api.nbp.pl/api/exchangerates/rates/a/uah/{start}/{end}/?format=json"
LOOKBACK_DAYS = 14
CHUNK_DAYS = 93


class RateError(Exception):
    pass


def http_get_json(url: str) -> dict:
    req = urllib.request.Request(
        url, headers={"Accept": "application/json", "User-Agent": "mm2finora"}
    )
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return json.loads(resp.read().decode("utf-8"), parse_float=Decimal)
    except urllib.error.HTTPError as e:
        if e.code == 404:  # NBP: no data for the span
            return {"rates": []}
        raise


def uah_to_pln(uah_minor: int, mid: Decimal) -> int:
    return int((Decimal(uah_minor) * mid).quantize(Decimal(1), ROUND_HALF_EVEN))


class NbpRates:
    def __init__(
        self,
        cache_path: Path,
        fetch: Callable[[str], dict] = http_get_json,
        today: date | None = None,
    ) -> None:
        self.today = today or date.today()
        self._requested_end: date | None = None
        self.cache_path = Path(cache_path)
        self.fetch = fetch
        self.covered: tuple[date, date] | None = None
        self.rates: dict[date, Decimal] = {}
        self._load()

    def _load(self) -> None:
        try:
            data = json.loads(self.cache_path.read_text(encoding="utf-8"))
            s, e = data["covered"]
            self.covered = (date.fromisoformat(s), date.fromisoformat(e))
            self.rates = {
                date.fromisoformat(k): Decimal(v) for k, v in data["rates"].items()
            }
        except (OSError, ValueError, KeyError, TypeError, ArithmeticError):
            self.covered = None
            self.rates = {}

    def _save(self) -> None:
        assert self.covered is not None
        data = {
            "covered": [d.isoformat() for d in self.covered],
            "rates": {d.isoformat(): str(v) for d, v in sorted(self.rates.items())},
        }
        self.cache_path.parent.mkdir(parents=True, exist_ok=True)
        tmp = self.cache_path.with_name(self.cache_path.name + ".tmp")
        tmp.write_text(json.dumps(data, indent=1), encoding="utf-8")
        os.replace(tmp, self.cache_path)

    def _fetch_span(self, start: date, end: date) -> dict[date, Decimal]:
        out: dict[date, Decimal] = {}
        cur = start
        while cur <= end:
            chunk_end = min(cur + timedelta(days=CHUNK_DAYS - 1), end)
            url = URL.format(start=cur.isoformat(), end=chunk_end.isoformat())
            try:
                payload = self.fetch(url)
                for item in payload["rates"]:
                    out[date.fromisoformat(item["effectiveDate"])] = Decimal(
                        str(item["mid"])
                    )
            except RateError:
                raise
            except (OSError, ValueError, KeyError, TypeError, ArithmeticError,
                    http.client.HTTPException) as e:
                raise RateError(f"NBP request failed for {url}: {e}") from e
            cur = chunk_end + timedelta(days=1)
        return out

    def prepare(self, dates: Iterable[date]) -> None:
        ds = list(dates)
        if not ds:
            return
        want_s = min(ds) - timedelta(days=LOOKBACK_DAYS)
        want_e = max(ds)
        self._requested_end = max(self._requested_end or want_e, want_e)
        if self.covered is None:
            gaps = [(want_s, want_e)]
            tail_start = want_s
        else:
            cs, ce = self.covered
            gaps = []
            if want_s < cs:
                gaps.append((want_s, cs - timedelta(days=1)))
            tail_start = ce + timedelta(days=1)
            if want_e > ce:
                gaps.append((tail_start, want_e))
        if not gaps:
            return
        fetched: dict[date, Decimal] = {}
        for s, e in gaps:
            fetched.update(self._fetch_span(s, e))
        self.rates.update(fetched)
        # NBP may not have published the most recent days yet: never mark them covered.
        new_end = want_e
        if want_e >= self.today - timedelta(days=1):
            new_end = max(fetched, default=tail_start - timedelta(days=1))
            new_end = min(new_end, want_e)
        if self.covered is None:
            if new_end < want_s:
                return
            self.covered = (want_s, new_end)
        else:
            self.covered = (min(cs, want_s), max(ce, new_end))
        self._save()

    def rate_on(self, d: date) -> tuple[Decimal, date]:
        end = self.covered[1] if self.covered else None
        if end is not None and self._requested_end is not None:
            end = max(end, self._requested_end)
        if self.covered is None or not (self.covered[0] <= d <= end):
            raise RateError(f"NBP rates not prepared for {d.isoformat()}")
        cur = d
        while cur >= self.covered[0]:
            if cur in self.rates:
                return self.rates[cur], cur
            cur -= timedelta(days=1)
        raise RateError(f"no NBP rate on or before {d.isoformat()}")
