"""The errors of the application."""


class OrderError(ValueError):
    """An order that cannot be made.

    The base class is the one of the language, and the attributes of an
    exception come with it: no class of a project declares "args".
    """

    def describe(self) -> str:
        """The words of the error."""
        return self.args[0]
