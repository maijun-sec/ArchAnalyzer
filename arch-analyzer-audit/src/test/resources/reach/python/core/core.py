"""The core of the reach program.

The program holds the twelve features that the two other programs of the audit
do not reach: a chain of calls, a group of parameters that travel together, a
type that takes its data from another package, two siblings that write the
same lines, a member that reads a field of an ancestor, an attribute that
three types read, a function at the scope of the module and a global variable
of another package.
"""

from config.config import Settings
from config.config import budget


class Base:
    """The base of the hierarchy: it holds the state that the middle reads."""

    def __init__(self):
        self.total = 0

    def value(self, amount: int) -> int:
        """Reads the state of the base."""
        return self.total + amount


class Middle(Base):
    """The middle: it reads the state of its ancestor."""

    def use(self, amount: int) -> int:
        """Reads the state of the ancestor."""
        return super().total + amount


class TwinOne(Base):
    """The first of the two twins: they write the same lines."""

    def same(self, amount: int) -> int:
        """The body that the other twin writes as well."""
        left = amount + 1
        right = amount + 2
        total = left + right
        sum = total + amount
        return sum


class TwinTwo(Base):
    """The second of the two twins."""

    def same(self, amount: int) -> int:
        """The body that the other twin writes as well."""
        left = amount + 1
        right = amount + 2
        total = left + right
        sum = total + amount
        return sum


class Registry:
    """The registry: three types read its state."""

    def __init__(self):
        self.count = 0

    def next(self) -> "Registry":
        """Hands the registry over."""
        return self

    def read(self) -> int:
        """Reads the state of the registry."""
        return self.count


class ReaderOne:
    """The first reader of the shared state."""

    def read(self, registry: Registry, settings: Settings) -> int:
        """Reads the state of the registry."""
        return registry.count


class ReaderTwo:
    """The second reader of the shared state."""

    def read(self, registry: Registry, settings: Settings) -> int:
        """Reads the state of the registry."""
        return registry.count


class ReaderThree:
    """The third reader of the shared state."""

    def read(self, registry: Registry, settings: Settings) -> int:
        """Reads the state of the registry."""
        return registry.count


class Chain:
    """The chain: a call made on the result of another call."""

    def run(self, registry: Registry) -> int:
        """The chain of calls."""
        return registry.next().read()


class Tally:
    """The type with the static member."""

    calls = 0

    @staticmethod
    def count(amount: int) -> int:
        """Counts one more."""
        Tally.calls = Tally.calls + amount
        return Tally.calls


class Reader:
    """The reader of the data of the other package."""

    def read(self, settings: Settings) -> int:
        """Reads the rate of the settings and the budget of the other package."""
        return settings.rate + budget


def helper(amount: int) -> int:
    """A function at the scope of the module."""
    return amount + 1
