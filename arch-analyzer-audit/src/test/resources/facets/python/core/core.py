"""The core of the facets program.

The program holds the facets that the three other programs of the audit do
not reach: an accessor, a member that a type overrides, an import that
nothing uses, a type that is abstract, a type that is an alias, a type whose
data the other package reads and a pair of parameters that travel together.
"""

from abc import ABC, abstractmethod
from typing import List


class Holder:
    """The type with the accessor: it reads its own state and nothing else."""

    def __init__(self):
        self._value = 0

    @property
    def value(self):
        """Reads the state of the type: it is an accessor."""
        return self._value


class Base:
    """The base of the hierarchy: the type that derives from it overrides its
    member."""

    def describe(self) -> str:
        """Describes the type."""
        return "base"


class Derived(Base):
    """The type that overrides the member of its base."""

    def describe(self) -> str:
        """Describes the type."""
        return "derived"


class Helper:
    """The type that holds the data that the other package reads."""

    def __init__(self):
        self.one = 1
        self.two = 2
        self.three = 3


class Counter:
    """The second type of the pair of parameters that travel together."""

    def __init__(self):
        self.count = 0


class Sketch(ABC):
    """The type that is abstract in the language that has abstract classes."""

    @abstractmethod
    def mark(self) -> int:
        """The operation that the abstract class declares."""


class Alias:
    """The type that is an alias in the language that has type aliases."""

    def __init__(self):
        self.value = 0
