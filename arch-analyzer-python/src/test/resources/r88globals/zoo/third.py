"""The third module of the zoo."""

from . import first


def read() -> int:
    """Reads the mode that another module binds."""
    return first.STRICT
