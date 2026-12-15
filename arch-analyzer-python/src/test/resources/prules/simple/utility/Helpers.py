"""A type that holds only static helpers.

nom = 3, nstatic = 3 and noa = 0. The criterion of the rule is nom >= 3
and nstatic == nom and noa == 0.
"""


class Helpers:
    """The type that holds only static helpers."""

    @staticmethod
    def one() -> int:
        """The first helper."""
        return 1

    @staticmethod
    def two() -> int:
        """The second helper."""
        return 2

    @staticmethod
    def three() -> int:
        """The third helper."""
        return 3
