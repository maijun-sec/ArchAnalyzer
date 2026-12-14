"""The types of the application."""


class Base:
    """The base of the things that can be closed."""

    def close(self) -> bool:
        """Close the thing."""
        return True


class Child(Base):
    """A thing that closes itself in its own way."""

    def close(self) -> bool:
        """Close the thing, in the way of the child."""
        self.closed = True
        return True
