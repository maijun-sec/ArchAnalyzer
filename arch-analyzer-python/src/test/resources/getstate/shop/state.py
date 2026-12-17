"""The state of the shop."""


class Basket:
    """A basket of the shop."""

    def __init__(self, items):
        self.items = items

    def dump(self):
        """The state of the basket."""
        # The language gives every object a state of its own, and the
        # source does not write the name of it down.
        return self.__getstate__()
