from intensive.Types import First, Second, Third

"""A method that reaches into three types and into twelve attributes.

atfd = 12 and fdp = 3. The criterion of the rule is atfd > 10 and
fdp <= 3, and the method is a feature envy as well, because it reads
nothing of its own class.
"""


class Intensive:
    """The class that reaches into the three types."""

    def total(self, first: First, second: Second, third: Third) -> int:
        """The sum of the twelve attributes of the three types."""
        result = (first.one + first.two + first.three + first.four
                  + second.one + second.two + second.three + second.four
                  + third.one + third.two + third.three + third.four)
        return result
