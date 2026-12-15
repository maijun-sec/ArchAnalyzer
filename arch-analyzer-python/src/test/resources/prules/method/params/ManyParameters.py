"""A method with six parameters.

nparam = 6, and the criterion of the rule is nparam > 4.
"""


class ManyParameters:
    """The type with the method of many parameters."""

    def combine(self, one: int, two: int, three: int,
                four: int, five: int, six: int) -> int:
        """The sum of the six parameters."""
        return one + two + three + four + five + six
