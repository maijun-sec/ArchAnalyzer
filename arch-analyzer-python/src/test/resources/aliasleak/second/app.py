"""The code that calls the members of the name."""

from first.aliases import Alias


def read(item: int) -> int:
    """Calls the members of the name that the import binds."""
    return Alias.value() + Alias.other() + item
