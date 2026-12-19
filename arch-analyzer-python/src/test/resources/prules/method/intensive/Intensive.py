from intensive.Types import First, Second, Third, Sparse

"""A method that calls the twelve operations of three types.

external_calls = 12 and external_types = 3. The criterion of the rule is
external_calls > 10 and external_types <= 3: the method calls a large number
of the operations of other types, and those calls concentrate in three
classes.
"""


class Intensive:
    """The class that calls the operations of the three types."""

    def total(self, first: First, second: Second, third: Third) -> int:
        """The sum of the twelve operations of the three types."""
        return (first.one() + first.two() + first.three() + first.four()
                + second.one() + second.two() + second.three() + second.four()
                + third.one() + third.two() + third.three() + third.four())

    def sparse(self, sparse: Sparse) -> int:
        """Three calls of one type: too few to be an intensive coupling."""
        return sparse.one() + sparse.two() + sparse.three()
