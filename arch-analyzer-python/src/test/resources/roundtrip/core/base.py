"""The base of every widget of the project."""


class Base:
    """The base class of the widgets."""

    def __init__(self, name: str):
        self.name = name

    def describe(self) -> str:
        """Describes the widget."""
        return self.name
