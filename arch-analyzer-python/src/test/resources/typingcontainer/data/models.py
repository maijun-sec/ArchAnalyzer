"""The models of the project."""


class Item:
    """An item of the project."""

    def __init__(self, total: int):
        """Holds the total of the item."""
        self.total = total
