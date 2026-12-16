"""A bag that is a dictionary of the standard library."""


class Bag(dict):
    """A bag of the shop."""

    def put(self, key, value):
        self[key] = value
        return self
