"""The code that uses the class of one of the two modules."""

from data.first import Item


def read(item: Item) -> int:
    """Reads a member of the item."""
    return item.left
