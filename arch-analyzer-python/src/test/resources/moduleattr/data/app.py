"""The code that reads the members of the module."""

from . import helper


def read_global():
    """Reads the global variable of the module."""
    return helper.LIMIT


def read_class(value):
    """Reads the class of the module."""
    return isinstance(value, helper.Widget)
