"""The orders of the shop."""


class Order:
    """An order of the shop."""

    def __init__(self, number: str, total: float):
        self.number = number
        self.total = total


class Registry:
    """Holds the orders of the shop."""

    def __init__(self, order: Order):
        self.order = order

    def total(self) -> float:
        """The total of the order with the tax of the shop."""
        # "self.tax" is never written in this class: the machinery of the
        # shop writes it when the registry is built.
        return self.order.total + self.tax


class Printer:
    """Prints the orders of the shop."""

    def show(self, order: Order) -> str:
        """The label of the order."""
        # "order.label" reads an attribute of another object: the model
        # holds no such attribute, and the gap stays a gap.
        return order.label
