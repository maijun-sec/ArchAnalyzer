"""An order whose state is written and read by the name of the attribute."""


class Order:
    """An order of the application."""

    def __init__(self, code: str):
        self.code = code
        # The total is written by its name: the source never writes
        # "self.total" anywhere.
        setattr(self, "total", 0)

    def add(self, amount: float) -> float:
        """Add an amount to the total of the order and return it."""
        total = getattr(self, "total")
        setattr(self, "total", total + amount)
        return getattr(self, "total")
