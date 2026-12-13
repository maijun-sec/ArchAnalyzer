"""The widgets of the project."""

import abc

from core.base import Base


class Widget(Base):
    """A widget of the project."""

    def __init__(self, name: str, size: int = 1):
        self.name = name
        self.size = size
        self._label = name
        self.__secret = "hidden"

    @property
    def label(self) -> str:
        """The label of the widget."""
        return self._label

    def resize(self, size: int) -> int:
        """Resizes the widget."""
        self.size = size
        return self.size

    def _internal(self) -> str:
        """The secret of the widget."""
        return self.__secret

    def to_base(self) -> Base:
        """Turns the widget into its base."""
        return Base(self.name)

    def describe_chain(self) -> str:
        """Describes the widget through its base."""
        first = self.to_base().describe()
        return first

    @staticmethod
    def build(name: str) -> int:
        """The length of the name of a widget."""
        return len(name)


class Drawable:
    """A widget that has to be drawn."""

    @abc.abstractmethod
    def draw(self) -> None:
        """Draws the widget."""
