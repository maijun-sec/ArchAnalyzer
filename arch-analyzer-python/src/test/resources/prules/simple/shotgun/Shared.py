"""A type whose attributes are read all over the place.

Three attributes, and two of them are read by three other types: noa = 3
and shared_attributes = 2. The criterion of the rule is
shared_attributes >= 2 and noa >= 3.
"""


class Shared:
    """The type whose attributes are read everywhere."""

    def __init__(self) -> None:
        """Writes the three attributes of the type."""
        self.first = 1
        self.second = 2
        self.third = 3
