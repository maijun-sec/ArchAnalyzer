"""The baskets of the application."""

from data.models import Item


class Basket:
    """Keeps the things it is given."""

    def __init__(self):
        self.items: list[Item] = []

    def add(self, item: Item) -> int:
        """Puts an item into the basket."""
        self.items.append(item)
        return len(self.items)

    def first_sku(self) -> str:
        """The number of the first item of the basket."""
        return self.items[0].sku

    def sku_of(self, others: list[Item]) -> str:
        """The number of the first item of another basket."""
        return others[0].sku

    def items_of(self) -> list[Item]:
        """The items of the basket."""
        return self.items
