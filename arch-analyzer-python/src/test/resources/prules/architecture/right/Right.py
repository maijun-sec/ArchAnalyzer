from left.Left import Left

"""The other half of the cycle.

The two packages call each other, which is what a cycle of the
package graph is made of.
"""


class Right:
    """The right half of the cycle."""

    def __init__(self) -> None:
        """Writes the counter of the half."""
        self.counter = 0

    def use(self, left: Left) -> int:
        """The value of the other half of the cycle."""
        self.counter = self.counter + 1
        return left.value(self.counter)

    def value(self, argument: int) -> int:
        """The value of the half."""
        result = argument
        result = result + self.counter
        return result
