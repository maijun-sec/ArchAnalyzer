"""The points of the shop."""

from collections import namedtuple


class Point(namedtuple('Point', 'x y')):
    """A point of the plane."""

    def total(self) -> int:
        """The sum of the coordinates of the point."""
        # The factory of the standard library gives the class the
        # coordinates, and the class holds them all the same.
        return self.x + self.y


Record = namedtuple('Record', 'name value')


class Row(Record):
    """A row of the table of the shop."""

    def label(self) -> str:
        """The name of the row."""
        return self.name
