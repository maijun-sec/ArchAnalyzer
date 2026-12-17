"""The context of the shop."""


class BaseContext:
    """The base of the contexts."""

    def pipe(self, duplex=True):
        """Makes a pipe."""
        return duplex


class Context(BaseContext):
    """The context of the shop."""

    def open(self, name):
        """Opens the name."""
        return name


default_context = Context()
