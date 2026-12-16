"""A class that holds attributes at run time."""


class Proxy:
    """A class that answers every attribute name."""

    def __getattr__(self, name):
        """Answers every name that is asked of it."""
        return "object"
