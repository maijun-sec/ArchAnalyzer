"""The classes that read the metadata the language writes on them."""


class Shape:
    """The shape: a class that reads its own metadata."""

    __slots__ = ('name',)

    def annotations(self):
        """Reads the annotations the interpreter writes on the class."""
        return Shape.__annotations__

    def parameters(self):
        """Reads the type parameters the interpreter writes on the class."""
        return Shape.__type_params__

    def weakref(self, shape):
        """Reads the weak reference the interpreter writes on the object."""
        return shape.__weakref__
