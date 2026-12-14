"""Something that reads a file without an encoding."""

from data.base import Base


class Derived(Base):
    """A reader that overrides the method of its base."""

    def read(self, path: str) -> str:
        """The content of the file at the path."""
        return path
