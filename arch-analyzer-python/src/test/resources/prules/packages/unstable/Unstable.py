from p1.One import One
from p2.Two import Two

"""The unstable package: it depends on two packages and one package depends
on it, so its instability is two divided by three.
"""


class Unstable:
    """The type of the unstable package."""

    def one(self) -> int:
        """Forwards to the one of the first package."""
        one = One()
        return one.one()

    def two(self) -> int:
        """Forwards to the two of the second package."""
        two = Two()
        return two.two()
