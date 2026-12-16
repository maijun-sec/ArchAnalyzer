"""The generic classes of the project."""

from typing import Generic


class TypeVar:
    """The stand-in of the project for the type variable of the standard library."""

    def __init__(self, name: str) -> None:
        """Holds the name of the type variable."""
        self.name = name


RT = TypeVar("RT")
CT = TypeVar("CT")
KT = TypeVar("KT")


class State(Generic[RT, CT, KT]):
    """A generic class of the project."""

    def __init__(self, mapping: dict, criteria: dict) -> None:
        """Holds the two maps of the state."""
        self.mapping = mapping
        self.criteria = criteria


class ResolutionImpossible(Exception):
    """A class that holds the causes of a failure."""

    causes: list
