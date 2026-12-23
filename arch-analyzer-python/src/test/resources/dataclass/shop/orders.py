"""The orders of the shop."""

from dataclasses import dataclass, field


@dataclass
class Order:
    """An order of the shop."""

    number: str
    total: float
    lines: list = field(default_factory=list)


@dataclass(frozen=True)
class Customer:
    """A customer of the shop."""

    name: str
    city: str = "Berlin"


class Cart:
    """A cart that is not a data class."""

    owner = "nobody"

    def add(self, order):
        """Put an order into the cart."""
        return order
