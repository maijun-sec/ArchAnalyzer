"""The billing of the shop.

The invoice imports a free function of the shop and calls it. The function
belongs to no class, so the call states no relation between two types, and
the package of the billing used to depend on nothing at all.
"""

from shop.helpers import total


class Invoice:
    """The invoice of an order."""

    def __init__(self, prices: list):
        self.prices = prices

    def amount(self) -> float:
        """The amount of the invoice."""
        return total(self.prices)
