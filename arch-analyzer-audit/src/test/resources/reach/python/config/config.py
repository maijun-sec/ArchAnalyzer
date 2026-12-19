"""The config package of the reach program."""


budget = 10


class Settings:
    """The settings of the program: the other package reads its state."""

    def __init__(self):
        self.rate = 0


class TwinThree:
    """The third twin: the two packages write the same lines."""

    def same(self, amount: int) -> int:
        """The body that the other twin writes as well."""
        left = amount + 1
        right = amount + 2
        total = left + right
        sum = total + amount
        return sum
