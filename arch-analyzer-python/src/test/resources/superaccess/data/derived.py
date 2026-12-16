"""The class that reads the members of its base through super."""

from data.base import Base


class Derived(Base):
    """Reads the property and the attribute of the base class."""

    def __init__(self, name: str):
        """Holds the name of the item."""
        super().__init__(name)

    def describe(self) -> str:
        """Reads the property and the attribute of the base class."""
        return super().label + super().name
