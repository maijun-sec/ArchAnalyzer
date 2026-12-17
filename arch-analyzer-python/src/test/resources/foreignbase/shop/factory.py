"""A base class that a factory of the standard library builds."""

from collections import namedtuple


class Row(namedtuple("Row", "name count")):
    """A row of the shop."""
