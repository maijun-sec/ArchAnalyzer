"""The order of the shop."""


class Order:
    """An order of the shop."""

    def __init__(self, total: int):
        """Holds the total of the order."""
        self.total = total

    def clone(self):
        """Copies the order."""
        return self.__class__(self.total)

    def read(self, name: str) -> int:
        """Reads an attribute the way the language does it."""
        return self.__getattribute__(name)
