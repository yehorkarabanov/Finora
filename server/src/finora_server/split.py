"""Who gets how much of a bill. The same rules as the app's `EventAnswerReader`, tested with the same examples
(contract/split-examples.json). Here they are only for a preview and for guests: what is recorded is worked out by the phone.
"""

from collections.abc import Hashable, Mapping, Sequence
from dataclasses import dataclass
from decimal import Decimal
from fractions import Fraction


@dataclass(frozen=True, slots=True)
class Part[P: Hashable]:
    """[minor] is None for "the rest". Weights say how the part is shared: {a: 1, b: 2} gives b two thirds."""

    minor: int | None
    weights: Mapping[P, Decimal]


class WrongSumError(ValueError):
    """The parts are more ([difference] above 0) or less than the bill."""

    def __init__(self, difference: int) -> None:
        super().__init__("The parts don't add up to the bill")
        self.difference = difference


def check[P: Hashable](total: int, parts: Sequence[Part[P]]) -> None:
    if not parts or any(not p.weights or any(w <= 0 for w in p.weights.values()) for p in parts):
        raise ValueError("Every part needs somebody it is for")
    if any(p.minor is not None and p.minor <= 0 for p in parts):
        raise ValueError("A part has to be more than 0")
    set_parts = [p.minor for p in parts if p.minor is not None]
    if len(parts) - len(set_parts) > 1:
        raise ValueError('Only one part can be "rest"')
    difference = sum(set_parts) - total
    if difference > 0 or (difference < 0 and len(set_parts) == len(parts)):
        raise WrongSumError(difference)


def is_equal[P: Hashable](parts: Sequence[Part[P]]) -> bool:
    """The same people in equal weights everywhere: stays "equally", so it follows the bill when that changes later."""
    return all(len(set(p.weights.values())) == 1 and p.weights.keys() == parts[0].weights.keys() for p in parts)


def divide[P: Hashable](total: int, parts: Sequence[Part[P]], payer: P) -> dict[P, int]:
    """Everybody's sum, rounded down. The lost minor units go to the payer, or to the first person if the payer has no share."""
    check(total, parts)
    rest = total - sum(p.minor for p in parts if p.minor is not None)
    exact: dict[P, Fraction] = {}
    for part in parts:
        minor = rest if part.minor is None else part.minor
        weights = sum(part.weights.values())
        for person, weight in part.weights.items():
            exact[person] = exact.get(person, Fraction(0)) + Fraction(minor) * Fraction(weight) / Fraction(weights)
    shares = {person: int(share) for person, share in exact.items()}
    lucky = payer if payer in shares else next(iter(shares))
    shares[lucky] += total - sum(shares.values())
    return {person: share for person, share in shares.items() if share > 0}
