"""A module that declares a class the other one shares the name of."""


class Requirement:
    """A class that the code does not mean."""

    def __init__(self, text):
        """Holds a value of its own."""
        self.value = text


class Widget:
    """A class that the qualified name does not mean."""

    def __init__(self, text):
        """Holds a size of its own."""
        self.size = text
