"""A type that holds data and nothing else.

Three public attributes, the constructor and one ordinary member: noa = 3,
nom_nonacc = 2 and wmc_sub = 2. The criterion of the rule is noa >= 3 and
nom_nonacc <= 2 and wmc_sub <= 3.
"""


class DataCarrier:
    """The carrier of the data."""

    def __init__(self) -> None:
        """Writes the three attributes of the carrier."""
        self.first = 1
        self.second = 2
        self.third = 3

    def describe(self) -> str:
        """Describes the carrier."""
        return "carrier"
