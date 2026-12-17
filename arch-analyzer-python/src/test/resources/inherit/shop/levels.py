"""The levels of the shop."""


class Base:
    """The base of the thing."""

    def __init__(self, name):
        self.name = name


class Middle(Base):
    """The middle of the thing."""


class Leaf(Middle):
    """The leaf of the thing."""

    def label(self) -> str:
        """Reads the name that the base declares."""
        # The attribute is declared two levels up, and the class that
        # reads it inherits it all the same.
        return self.name
