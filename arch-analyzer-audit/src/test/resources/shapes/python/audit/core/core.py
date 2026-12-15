"""The core of the shapes program.

The same program as in the other seven languages: a hierarchy of three types, a
contract and the type that keeps it, an enumeration, the counter of the module,
a recursion and two members with the same body.
"""

from enum import Enum


class Base:
    """The base of the hierarchy: it holds the state."""

    def __init__(self):
        self.seed = 0

    def value(self) -> int:
        return self.seed


class Middle(Base):
    """The middle of the hierarchy."""

    def twice(self) -> int:
        return self.value() * 2


class Leaf(Middle):
    """The leaf of the hierarchy."""

    def quad(self) -> int:
        return self.twice() * 2


class Contract:
    """A contract."""

    def contract(self) -> int:
        raise NotImplementedError


class ContractImpl(Contract):
    """The type that keeps the contract."""

    def contract(self) -> int:
        return 7


class Color(Enum):
    """An enumeration."""

    RED = 1
    GREEN = 2
    BLUE = 3


total = 0


class Counter:
    """The counter of the module."""

    def bump(self) -> int:
        global total
        total = total + 1
        return total


class Recur:
    """The recursion."""

    def fact(self, n: int) -> int:
        if n <= 1:
            return 1
        return n * self.fact(n - 1)


class Twin:
    """The type with two members of the same body."""

    def one(self) -> int:
        a = 1
        b = 2
        c = 3
        d = 4
        e = 5
        return a + b + c + d + e

    def two(self) -> int:
        a = 1
        b = 2
        c = 3
        d = 4
        e = 5
        return a + b + c + d + e