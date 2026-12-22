from callee1.CalleeOne import CalleeOne
from callee2.CalleeTwo import CalleeTwo
from callee3.CalleeThree import CalleeThree
from callee4.CalleeFour import CalleeFour
from callee5.CalleeFive import CalleeFive

"""The schizophrenic module of the sample.

Five packages use it (the five callers) and it uses five packages (the five
callees), so ca = 5 and ce = 5 and its instability is one half. The criterion
of the schizophrenic module is ca >= 5 and ce >= 5.

The class holds five members and delegates none of them: the delegation
count is zero and the member count is five, so the criterion of the middle
man (nom >= 2 and delegations >= nom - 1) does not hold.

Three of the five members read the state of the class, so three of the ten
pairs of members are related and its cohesion is three tenths: the criterion
of the schizophrenic class (tcc < 0.2 and client_classes > 2) does not hold either.

"""


class Center:
    """The type of the module."""

    counter: int = 0

    def one(self, callee: CalleeOne, second: CalleeTwo, third: CalleeThree) -> int:
        """The member that talks to the first three of the five packages."""
        return callee.value() + second.amount() + third.total()

    def two(self, callee: CalleeFour, other: CalleeFive) -> int:
        """The member that talks to the fourth and the fifth of the five packages."""
        return callee.figure() + other.count()

    def count(self) -> int:
        """The member that counts the packages the module uses."""
        return self.counter + 5

    def size(self) -> int:
        """The member that counts the packages that use the module."""
        return self.counter + 17

    def total(self) -> int:
        """The member that counts the packages on both sides."""
        return self.counter + 23
