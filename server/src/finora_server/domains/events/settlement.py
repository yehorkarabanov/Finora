"""Who pays whom so that everybody is even with as few payments as possible. The app's `FewestTransfers`, tested with the same
examples (contract/settle-examples.json).
"""

from collections.abc import Hashable, Mapping
from typing import NamedTuple

EXACT = 14
"""Up to this many people every way to group them is tried; more would take too long and settle almost as well."""


class Settlement[P: Hashable](NamedTuple):
    payer: P
    receiver: P
    minor: int


def fewest_transfers[P: Hashable](balances: Mapping[P, int]) -> list[Settlement[P]]:
    """[balances] is what each person is to get, negative for what they are to pay; together they are 0. People whose balances
    add up to 0 among themselves need one payment less, so the most such groups give the fewest payments.
    """
    unsettled = [(person, minor) for person, minor in balances.items() if minor]
    if sum(minor for _, minor in unsettled):
        raise ValueError("The balances don't add up to 0")
    groups = _groups(unsettled) if len(unsettled) <= EXACT else [unsettled]
    return [payment for group in groups for payment in _pay_off(group)]


def _groups[P: Hashable](unsettled: list[tuple[P, int]]) -> list[list[tuple[P, int]]]:
    """As many groups as possible, each adding up to 0."""
    full = (1 << len(unsettled)) - 1
    sums, most, leaves = [0] * (full + 1), [0] * (full + 1), [0] * (full + 1)
    for people in range(1, full + 1):
        lowest = (people & -people).bit_length() - 1
        sums[people] = sums[people & (people - 1)] + unsettled[lowest][1]
        best = -1
        for i in range(len(unsettled)):
            if people & (1 << i) and most[people ^ (1 << i)] > best:
                best, leaves[people] = most[people ^ (1 << i)], i
        most[people] = best + (sums[people] == 0)
    groups: list[list[int]] = []
    people = full
    while people:
        if sums[people] == 0:
            groups.append([])
        groups[-1].append(leaves[people])
        people ^= 1 << leaves[people]
    return [[unsettled[i] for i in group] for group in sorted(sorted(group) for group in groups)]


def _pay_off[P: Hashable](group: list[tuple[P, int]]) -> list[Settlement[P]]:
    """Whoever owes the most pays whoever gets the most: every payment makes somebody even."""
    left = dict(group)
    payments: list[Settlement[P]] = []
    while left:
        payer, receiver = min(left, key=lambda p: left[p]), max(left, key=lambda p: left[p])
        minor = min(-left[payer], left[receiver])
        payments.append(Settlement(payer, receiver, minor))
        for person, change in ((payer, minor), (receiver, -minor)):
            left[person] += change
            if not left[person]:
                del left[person]
    return payments
