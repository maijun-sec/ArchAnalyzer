"""The service of the shop."""

from pkg.models import Order


class Basket:
    """The basket of the shop."""

    def __init__(self):
        self.order = Order()

    def current(self):
        """The order the basket holds."""
        return self.order


class Service:
    """The service of the shop."""

    def copied(self):
        """The order that the copy of an order hands back."""
        order = Order().copy()
        return order

    def fresh(self):
        """The order that the factory hands back."""
        return Order().fresh()

    def held(self):
        """The order that the basket holds."""
        return Basket().current()

    def total_of(self):
        """The total of the order the service holds."""
        return Order().copy().total
