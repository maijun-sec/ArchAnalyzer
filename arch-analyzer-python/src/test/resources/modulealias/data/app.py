"""The code that reads the names of the module."""

from . import helper


def read_import():
    """Reads the name that the module binds by an import."""
    return helper.tool


def read_global():
    """Reads the global variable of the module."""
    return helper.LIMIT


def read_missing():
    """Reads a name that the module does not hold."""
    return helper.absent
