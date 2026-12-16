"""The models of the shop."""


class Order:
    """An order of the shop."""

    def __init__(self, total: int):
        """Holds the total of the order."""
        self.total = total
