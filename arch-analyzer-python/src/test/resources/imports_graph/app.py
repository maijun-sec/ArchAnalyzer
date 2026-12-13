"""The entry point of the shop."""

import os

from shop.helpers import total


def build() -> float:
    """The price of a product of the shop."""
    os.getcwd()
    return total([])
