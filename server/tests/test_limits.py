import pytest

from finora_server.limits import Limits, Rule, TooManyError


class Clock:
    now = 1000.0

    def __call__(self):
        return self.now


def test_a_limit_is_per_subject_and_recovers():
    clock = Clock()
    limits = Limits(clock)
    rule = Rule("app", 3, 60)
    for _ in range(3):
        limits.hit(rule, "a")
    with pytest.raises(TooManyError) as refused:
        limits.hit(rule, "a")
    assert refused.value.retry_after == 20
    limits.hit(rule, "b")
    clock.now += 20
    limits.hit(rule, "a")
    with pytest.raises(TooManyError):
        limits.hit(rule, "a")


def test_refused_requests_do_not_make_the_wait_longer():
    clock = Clock()
    limits = Limits(clock)
    rule = Rule("app", 1, 10)
    limits.hit(rule, "a")
    for _ in range(50):
        with pytest.raises(TooManyError):
            limits.hit(rule, "a")
    clock.now += 10
    limits.hit(rule, "a")


def test_waiting_grows_after_five_failures_up_to_a_quarter_of_an_hour():
    clock = Clock()
    limits = Limits(clock)
    for _ in range(4):
        limits.fail("a")
    limits.check_wait("a")
    waits = []
    for _ in range(12):
        limits.fail("a")
        with pytest.raises(TooManyError) as refused:
            limits.check_wait("a")
        waits.append(refused.value.retry_after)
    assert waits[:4] == [10, 20, 40, 80]
    assert waits[-1] == 900
    clock.now += 900
    limits.check_wait("a")
    limits.succeed("a")
    limits.fail("a")
    limits.check_wait("a")


def test_many_subjects_do_not_fill_the_memory():
    limits = Limits(Clock())
    limits.MAX_SUBJECTS = 100
    for i in range(1000):
        limits.hit(Rule("app", 1, 10), str(i))
        limits.fail(str(i))
    assert len(limits._full_at) == 100
    assert len(limits._failures) == 100
