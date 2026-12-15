from right.Right import Right

"""One half of a cycle.

This package depends on the other one and the other one depends on
this one, so the package graph holds a cycle of two packages.
"""


class Left:
    """The left half of the cycle."""

    def __init__(self) -> None:
        """Writes the counter of the half."""
        self.counter = 0

    def use(self, right: Right) -> int:
        """The value of the other half of the cycle."""
        self.counter = self.counter + 1
        return right.value(self.counter)

    def value(self, argument: int) -> int:
        """The value of the half."""
        return argument + self.counter
