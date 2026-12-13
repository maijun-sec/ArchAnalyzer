"""A basket that reaches into the data of other objects.

The bodies of the methods of the basket read the data of the objects they
hold: the key of a dictionary and the attribute of an element of a list.
Those reads are data accesses, and the measures of the coupling are
computed from them.
"""

from data.config import Config
from data.product import Product


class Basket:
    """A basket of products."""

    def __init__(self, config: Config):
        self.config = config
        self.items = []

    def first(self) -> int:
        """The number of the first item of the basket."""
        return self.items[0]

    def timeout(self) -> int:
        """The timeout the application is configured with."""
        return self.config["timeout"]

    def sku(self, products: list[Product]) -> str:
        """The number of the first product of the list."""
        return products[0].sku
