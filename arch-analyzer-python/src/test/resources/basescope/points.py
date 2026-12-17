"""A module whose class declares its attributes in its slots."""


class Point:
    """A class that holds the attributes it names in its slots."""

    __slots__ = ("x", "y")

    def total(self):
        return self.x + self.y
