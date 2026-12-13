"""The containers of the standard library that a project holds.

Every container of this sample belongs to the standard library, not to the
model of the project: a list, a list that is a local variable and a list that
is a parameter. A call that is made on one of them is not a gap in the model.
"""


class Item:
    """Something that is kept."""

    def __init__(self, name: str):
        self.name = name


class Basket:
    """Keeps the things it is given."""

    def __init__(self):
        self.items = []
        self.known = []

    def add(self, item: Item) -> int:
        """Puts an item into the basket."""
        self.items.append(item)
        self.known.append(item)
        return len(self.items)

    def add_to_a_list(self, item: Item) -> int:
        """Puts an item into a list that is a local variable."""
        bucket = []
        bucket.append(item)
        return len(bucket)

    def add_to_a_parameter(self, bucket: list, item: Item) -> int:
        """Puts an item into a list that is a parameter."""
        bucket.append(item)
        return len(bucket)
