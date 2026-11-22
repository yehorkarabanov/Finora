import json
from datetime import date, timedelta
from decimal import Decimal

import pytest

from mm2finora.rates import NbpRates, RateError, uah_to_pln


def make_fetch(log, mid="0.0934"):
    def fetch(url):
        log.append(url)
        parts = url.split("/uah/")[1].split("/")
        s, e = date.fromisoformat(parts[0]), date.fromisoformat(parts[1])
        rates = []
        d = s
        while d <= e:
            if d.weekday() < 5:
                rates.append({"effectiveDate": d.isoformat(), "mid": Decimal(mid)})
            d += timedelta(days=1)
        return {"rates": rates}

    return fetch


def spans(log):
    out = []
    for url in log:
        parts = url.split("/uah/")[1].split("/")
        out.append((date.fromisoformat(parts[0]), date.fromisoformat(parts[1])))
    return out


def test_weekend_uses_previous_business_day(tmp_path):
    log = []
    r = NbpRates(tmp_path / "c.json", make_fetch(log))
    r.prepare([date(2024, 9, 8)])
    assert r.rate_on(date(2024, 9, 8)) == (Decimal("0.0934"), date(2024, 9, 6))


def test_window_starts_before_first_date(tmp_path):
    log = []
    NbpRates(tmp_path / "c.json", make_fetch(log)).prepare([date(2025, 1, 1)])
    assert "/uah/2024-12-18/" in log[0]


def test_chunks_at_most_93_days(tmp_path):
    log = []
    NbpRates(tmp_path / "c.json", make_fetch(log)).prepare(
        [date(2024, 1, 1), date(2024, 7, 18)]
    )
    assert len(log) > 1
    assert all((e - s).days + 1 <= 93 for s, e in spans(log))


def test_cache_reused_offline(tmp_path):
    p = tmp_path / "sub" / "c.json"
    NbpRates(p, make_fetch([])).prepare([date(2024, 9, 8)])

    def boom(url):
        raise OSError("offline")

    r = NbpRates(p, boom)
    r.prepare([date(2024, 9, 8)])
    assert r.rate_on(date(2024, 9, 8))[1] == date(2024, 9, 6)


def test_prepare_fetches_only_uncovered_span(tmp_path):
    p = tmp_path / "c.json"
    NbpRates(p, make_fetch([])).prepare([date(2024, 9, 1), date(2024, 9, 30)])
    log = []
    r = NbpRates(p, make_fetch(log))
    r.prepare([date(2024, 9, 10), date(2024, 10, 10)])
    assert spans(log) == [(date(2024, 10, 1), date(2024, 10, 10))]
    r.prepare([date(2024, 9, 10)])
    assert len(log) == 1


def test_prepare_empty_is_noop(tmp_path):
    log = []
    NbpRates(tmp_path / "c.json", make_fetch(log)).prepare([])
    assert log == []


def test_fetch_failure_without_cache_raises(tmp_path):
    def boom(url):
        raise OSError("offline")

    with pytest.raises(RateError, match="NBP"):
        NbpRates(tmp_path / "c.json", boom).prepare([date(2024, 9, 8)])


def test_rate_on_outside_covered_range_raises(tmp_path):
    r = NbpRates(tmp_path / "c.json", make_fetch([]))
    r.prepare([date(2024, 9, 8)])
    with pytest.raises(RateError):
        r.rate_on(date(2024, 9, 9))
    with pytest.raises(RateError):
        r.rate_on(date(2020, 1, 1))


def test_rate_on_without_prepare_raises(tmp_path):
    with pytest.raises(RateError):
        NbpRates(tmp_path / "c.json", make_fetch([])).rate_on(date(2024, 9, 8))


def test_cache_file_is_json_with_string_rates(tmp_path):
    p = tmp_path / "c.json"
    NbpRates(p, make_fetch([])).prepare([date(2024, 9, 6)])
    data = json.loads(p.read_text(encoding="utf-8"))
    assert data["covered"] == ["2024-08-23", "2024-09-06"]
    assert data["rates"]["2024-09-06"] == "0.0934"


def test_uah_to_pln_half_even():
    assert uah_to_pln(142344, Decimal("0.0995")) == 14163
    assert uah_to_pln(5, Decimal("0.5")) == 2


def test_recent_span_is_not_cached_past_last_published_day(tmp_path):
    today = date(2024, 9, 10)  # Tuesday; NBP has published through Monday 09-09 only
    p = tmp_path / "c.json"

    def fetch(url):
        return {"rates": [{"effectiveDate": "2024-09-09", "mid": Decimal("0.1")}]}

    r = NbpRates(p, fetch, today=today)
    r.prepare([date(2024, 9, 10)])
    assert r.rate_on(date(2024, 9, 10)) == (Decimal("0.1"), date(2024, 9, 9))
    assert json.loads(p.read_text(encoding="utf-8"))["covered"][1] == "2024-09-09"
    log = []
    r2 = NbpRates(p, make_fetch(log), today=date(2024, 9, 11))
    r2.prepare([date(2024, 9, 10)])
    assert spans(log) == [(date(2024, 9, 10), date(2024, 9, 10))]


def test_recent_span_with_nothing_published_stays_uncached(tmp_path):
    p = tmp_path / "c.json"
    r = NbpRates(p, lambda url: {"rates": []}, today=date(2024, 9, 10))
    r.prepare([date(2024, 9, 10)])
    r2 = NbpRates(p, make_fetch([]), today=date(2024, 9, 10))
    assert r2.covered is None or r2.covered[1] < date(2024, 9, 10)


def test_bad_mid_and_http_errors_become_rate_error(tmp_path):
    import http.client

    with pytest.raises(RateError):
        NbpRates(tmp_path / "a.json", lambda u: {"rates": [
            {"effectiveDate": "2024-09-06", "mid": "abc"}]}).prepare([date(2024, 9, 6)])

    def boom(url):
        raise http.client.IncompleteRead(b"")

    with pytest.raises(RateError):
        NbpRates(tmp_path / "b.json", boom).prepare([date(2024, 9, 6)])


def test_corrupt_cache_value_is_ignored(tmp_path):
    p = tmp_path / "c.json"
    p.write_text(json.dumps({"covered": ["2024-09-01", "2024-09-30"],
                             "rates": {"2024-09-02": "xx"}}), encoding="utf-8")
    r = NbpRates(p, make_fetch([]))
    assert r.covered is None


def test_empty_long_span_is_split_until_data_found(tmp_path):
    inner = make_fetch([])

    def fetch(url):
        parts = url.split("/uah/")[1].split("/")
        if (date.fromisoformat(parts[1]) - date.fromisoformat(parts[0])).days + 1 > 60:
            return {"rates": []}
        return inner(url)

    p = tmp_path / "c.json"
    r = NbpRates(p, fetch, today=date(2030, 1, 1))
    r.prepare([date(2024, 6, 3), date(2024, 8, 30)])
    d = date(2024, 5, 20)
    while d <= date(2024, 8, 30):
        if d.weekday() < 5:
            assert r.rate_on(d)[1] == d
        d += timedelta(days=1)


def test_rate_on_refuses_stale_fallback(tmp_path):
    p = tmp_path / "c.json"
    r = NbpRates(p, lambda u: {"rates": [{"effectiveDate": "2024-09-10", "mid": Decimal("0.1")}]},
                 today=date(2030, 1, 1))
    r.prepare([date(2024, 9, 20)])
    with pytest.raises(RateError, match="2024-09-20.*2024-09-10"):
        r.rate_on(date(2024, 9, 20))
    assert r.rate_on(date(2024, 9, 14))[1] == date(2024, 9, 10)
