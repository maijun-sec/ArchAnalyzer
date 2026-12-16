"""The base class of the sample."""


class Base:
    """Holds the name of the item and gives it a label."""

    def __init__(self, name: str):
        """Holds the name of the item."""
        self.name = name

    @property
    def label(self) -> str:
        """The label of the item."""
        return self.name.upper()
