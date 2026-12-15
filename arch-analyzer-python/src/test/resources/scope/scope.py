"""The scope of the names of Python.

The module holds a global variable and a type that has an attribute of the
same name. The attribute is not a read of the global, and the declaration
that says the name is the global is a read of it.
"""


total = 0


class Helper:
    """The type that has an attribute of the same name as the global."""

    def __init__(self):
        self.total = 0

    def add(self, value: int) -> int:
        """The attribute of the own type is not a read of the global."""
        self.total = self.total + value
        return self.total

    def bump(self) -> int:
        """The declaration says that the name is the global."""
        global total
        total = total + 1
        return total

    def shadow(self) -> int:
        """A local variable of the same name hides the global."""
        total = 7
        return total


def read_global() -> int:
    """A function of the module reads the global."""
    return total
