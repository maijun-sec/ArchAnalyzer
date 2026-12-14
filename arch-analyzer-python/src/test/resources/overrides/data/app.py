"""A caller that reaches an overridden operation and a builtin attribute."""

from data.models import Child


class App:
    """The application that closes the things."""

    def close_it(self, item: Child) -> bool:
        """Close a thing through the operation that replaces the one of the base."""
        return item.close()

    def name_of(self) -> str:
        """Read the name of the class of the object."""
        return self.__class__.__name__
