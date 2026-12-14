"""An order whose state is reached through the dictionary of its attributes."""


class Order:
    """An order of the application."""

    def __init__(self, code: str):
        self.code = code
        # The total is written through the dictionary of the attributes,
        # not as "self.total".
        self.__dict__["total"] = 0

    def add(self, amount: float) -> float:
        """Add an amount to the total of the order and return it."""
        total = self.__dict__["total"]
        self.__dict__["total"] = total + amount
        return self.__dict__["total"]

