"""The marks of the shop."""


class Whitespace:
    """The whitespace of the shop."""

    S, T = ' \t'


def read(space):
    """Reads the space of the shop."""
    # The assignment binds the names "S" and "T" at once, and the class
    # holds an attribute for each of them.
    return Whitespace.S + space
