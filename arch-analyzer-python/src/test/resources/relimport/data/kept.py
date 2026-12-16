"""A class that derives from a class a relative import names."""

from .base import Base


class Kept(Base):
    """A class of the project."""

    def keep(self):
        """Keeps a thing."""
        return 1
