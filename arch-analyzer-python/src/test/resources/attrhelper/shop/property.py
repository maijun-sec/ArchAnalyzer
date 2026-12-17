"""The properties of the shop."""


def defproperty(cls, name, doc):
    """Gives the class a property under the name."""
    def getter(self):
        """Reads the value of the property."""
        return getattr(self, "_" + name)

    def setter(self, value):
        """Writes the value of the property."""
        setattr(self, "_" + name, value)

    setattr(cls, name, property(getter, setter, doc=doc))


class Node:
    """A node of the shop."""

    def __init__(self, name):
        self._name = name

    def label(self) -> str:
        """Reads the name of the node."""
        # The helper gives the class the property, and the class holds
        # the name all the same.
        return self.name


defproperty(Node, "name", doc="The name of the node.")
