"""A class that builds itself."""


class Thing:
    """A thing of the shop."""

    def __init__(self, name):
        """Names the thing."""
        self.name = name

    def clone(self):
        """Clones the thing."""
        return Thing.__new__(Thing)
