"""Cuts the items of the shop."""

from . import limits
from . import tools

BOUND = limits.end
LOOSE = tools.marker


def cut(items):
    """The values of the bounds."""
    return BOUND.value, LOOSE.value
