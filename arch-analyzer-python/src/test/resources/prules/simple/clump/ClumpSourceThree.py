from clump.Name import Name
from clump.Ratio import Ratio
from clump.Size import Size

"""A type that carries the two groups, once each.

The pair Name and Ratio travels together in three signatures and so does
the pair Name and Size, so there are two groups.
"""


class ClumpSourceThree:
    """The type that carries the two groups."""

    def take(self, name: Name, ratio: Ratio) -> None:
        """Takes the name and the ratio of a group."""

    def give(self, name: Name, size: Size) -> None:
        """Gives the name and the size of a group."""
