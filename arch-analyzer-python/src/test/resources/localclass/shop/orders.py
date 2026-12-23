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

def make_pair():
    """Builds a pair of the shop."""
    class Base:
        """The base of the pair."""

        def value(self):
            """The value of the base."""
            return 1

    class Pair(Base):
        """A pair of the shop."""

        def amount(self):
            """The amount of the pair."""
            return self.value() + 1

    return Pair()


def make_unknown(base):
    """Builds a class of an unknown base."""
    class Unknown(base):
        """A class of an unknown base."""

        def value(self):
            """The value of the unknown."""
            return 2

    return Unknown()


def make_nested():
    """Builds a class of a nested function."""
    def build():
        """Builds the class."""
        class Nested:
            """A class of the nested function."""

            def value(self):
                """The value of the nested."""
                return 3

        return Nested()

    return build()
