"""The models of the shop."""


class Order:
    """An order of the shop."""

    def __init__(self):
        self.total = 0

    def copy(self):
        """A copy of this order."""
        return self

    def fresh(self):
        """A new order."""
        return Order()

    def nothing(self):
        """No order at all."""
        return None
