"""The code that calls the members of the classes."""

from holders import Holder
from plain import Plain


def use(holder: Holder, plain: Plain):
    """Reads a member of the holder and a member of the plain thing."""
    value = holder.value()
    missing = plain.missing()
    return value, missing
