"""A type that nobody uses.

is_abstract = 1, fanin = 0 and nom = 1. The criterion of the rule is
is_abstract == 1 and fanin == 0 and nom >= 1.
"""

from abc import abstractmethod


class Lonely:
    """The abstract type that nobody uses."""

    @abstractmethod
    def one(self) -> int:
        """The one operation of the type."""
        raise NotImplementedError
