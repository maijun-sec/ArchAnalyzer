"""The shapes of the shop."""


class ShapeMeta(type):
    """The metaclass that gives every shape of the shop its kind."""

    def __init__(cls, name, bases, namespace):
        super().__init__(name, bases, namespace)
        cls.kind = "round"


class Shape(metaclass=ShapeMeta):
    """A shape of the shop."""

    def kind_of(self) -> str:
        """The kind that the metaclass gave the class."""
        return self.kind
