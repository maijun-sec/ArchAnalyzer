"""The classes that carry the names of classes of the standard library."""


class BytesIO:
    """A class of the project that carries the name of a class of the standard library."""

    def read(self) -> int:
        """A member of the class."""
        return 1


class TypeVar:
    """A class of the project that carries the name of the type variable of the standard library."""

    def __init__(self, name: str) -> None:
        """Holds the name of the type variable."""
        self.name = name
