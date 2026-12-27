import pytest

from finora_server.infrastructure.limits import Limits, TooManyError, rule


async def test_a_limit_is_per_subject_and_recovers(clock):
    limits, three = Limits(), rule("app", 3, 60)
    for _ in range(3):
        await limits.hit(three, "a")
    with pytest.raises(TooManyError) as refused:
        await limits.hit(three, "a")
    await limits.hit(three, "b")
    await limits.hit(rule("another", 3, 60), "a")
    for _ in range(5):
        # Whoever waits as long as they were told gets in after a few times: it is an estimate.
        clock.shift(refused.value.retry_after)
        try:
            await limits.hit(three, "a")
            break
        except TooManyError as again:
            refused.value.retry_after = again.retry_after
    else:
        pytest.fail("never let in again")


async def test_refused_requests_do_not_make_the_wait_longer(clock):
    limits, one = Limits(), rule("app", 1, 10)
    await limits.hit(one, "a")
    for _ in range(50):
        with pytest.raises(TooManyError):
            await limits.hit(one, "a")
    clock.shift(20)
    await limits.hit(one, "a")


async def test_what_is_forgotten_counts_no_more():
    limits, one = Limits(), rule("app", 1, 10)
    for _ in range(3):
        await limits.hit(one, "a")
        await limits.forget(one, "a")
