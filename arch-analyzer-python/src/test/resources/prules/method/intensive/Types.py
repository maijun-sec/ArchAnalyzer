"""The three types whose operations the method of the other file calls."""


class First:
    """One of the three types whose operations the method calls."""

    def one(self) -> int:
        """The one operation."""
        return 1

    def two(self) -> int:
        """The two operation."""
        return 2

    def three(self) -> int:
        """The three operation."""
        return 3

    def four(self) -> int:
        """The four operation."""
        return 4


class Second:
    """One of the three types whose operations the method calls."""

    def one(self) -> int:
        """The one operation."""
        return 1

    def two(self) -> int:
        """The two operation."""
        return 2

    def three(self) -> int:
        """The three operation."""
        return 3

    def four(self) -> int:
        """The four operation."""
        return 4


class Third:
    """One of the three types whose operations the method calls."""

    def one(self) -> int:
        """The one operation."""
        return 1

    def two(self) -> int:
        """The two operation."""
        return 2

    def three(self) -> int:
        """The three operation."""
        return 3

    def four(self) -> int:
        """The four operation."""
        return 4


class Sparse:
    """A type with three operations only."""

    def one(self) -> int:
        """The one operation."""
        return 1

    def two(self) -> int:
        """The two operation."""
        return 2

    def three(self) -> int:
        """The three operation."""
        return 3
