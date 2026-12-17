"""The models of the shop."""


class Meta(type):
    """A metaclass of its own."""


class Model(type(Meta)):
    """A model whose base is written as an expression."""

    def __init__(self, name):
        self.name = name

    def label(self) -> str:
        """The name of the model."""
        return self.name


FLAG = True


class Chosen(Meta if FLAG else object):
    """A model whose base is chosen at run time."""
