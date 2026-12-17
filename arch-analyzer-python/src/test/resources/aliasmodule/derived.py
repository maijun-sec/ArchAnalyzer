"""The class that derives from a class outside the project."""
from abc import ABC


class Derived(ABC):
    """A class whose base class the model does not hold."""

    def read(self):
        """The read that reaches an ancestor the model does not hold."""
        return super().total
