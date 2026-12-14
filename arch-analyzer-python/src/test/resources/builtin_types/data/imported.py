"""A module that binds a name of the language itself."""

from data.models import ValueError


class Failing(ValueError):
    """An order that failed.

    The module binds the name itself, so the base class is the one of the
    project and not the one of the language.
    """
