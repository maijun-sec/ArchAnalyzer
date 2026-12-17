"""A module that names a name the project binds to several classes."""

from ambiguous import Choice


def pick(choice: Choice):
    """Reads a member of a class the name does not tell apart."""
    return choice.show()
