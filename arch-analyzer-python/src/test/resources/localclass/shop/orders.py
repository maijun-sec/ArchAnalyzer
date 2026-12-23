"""The orders of the shop."""


class Order:
    """An order of the shop."""

    def total(self):
        """The total of the order."""
        class Line:
            """A line of the order."""

            def __init__(self, price):
                self.price = price

            def amount(self):
                """The amount of the line."""
                return self.price

        return Line(3).amount()


def make_discount():
    """Builds a discount of the shop."""
    class Discount:
        """A discount of the shop."""

        def percent(self):
            """The percent of the discount."""
            return 5

    return Discount()


class Maker:
    """A maker of holders."""

    def build(self):
        """Builds a holder of the class the receiver holds."""
        class Holder(self.theclass):
            """A holder of the class the receiver holds."""

            def value(self):
                """The value of the holder."""
                return 1

        return Holder


def tax():
    """The tax of the shop."""
    return 7