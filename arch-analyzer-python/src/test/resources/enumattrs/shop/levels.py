"""The levels of the shop."""

from enum import IntEnum


def simple(enum_base):
    """A decorator that builds the class as an enum of that base."""
    def decorate(cls):
        """The class that the decorator builds."""
        return enum_base(cls)
    return decorate


@simple(IntEnum)
class Level:
    """A level of the shop."""

    LOW = 1
    HIGH = 2

    def label(self) -> str:
        """The label of the level."""
        # The machinery of the enum gives the member its name and its
        # value, and the source does not write them down.
        return self.name + str(self.value)
