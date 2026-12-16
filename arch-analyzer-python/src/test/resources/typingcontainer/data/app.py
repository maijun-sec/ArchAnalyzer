"""The code that names a container of the standard library by the name of typing."""

from typing import List

from data.models import Item


def read(items: List[Item]) -> int:
    """Reads a member of the first item."""
    items.append(Item(1))
    return items[0].total
