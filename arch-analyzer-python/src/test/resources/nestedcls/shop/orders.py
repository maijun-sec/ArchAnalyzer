"""The orders of the shop."""


class Order:
    """An order of the shop."""

    class Line:
        """A line of an order."""

        def __init__(self, sku: str, count: int):
            self.sku = sku
            self.count = count

        def total(self) -> int:
            """The total of the line."""
            return self.count * 2

    class BulkLine(Line):
        """A line of an order that comes in bulk."""

        def total(self) -> int:
            """The total of the line."""
            return self.count * 20

    def __init__(self, number: str):
        self.number = number

    def first_line(self):
        """The first line of the order."""
        # The class that the body of the class declares is a class of the
        # project as well, and the class holds it under its name.
        return self.Line("book", 2)

    def line_class(self):
        """The class of the lines of the order."""
        return Order.Line
