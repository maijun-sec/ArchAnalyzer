"""The errors of the application."""


class OrderError(ValueError):
    """An order that cannot be made.

    The language writes the traceback of the exception on it, and the
    exception it was raised from and the one it was raised in the
    context of. No class of a project declares them.
    """

    def traceback_of(self):
        """The traceback of the error."""
        return self.__traceback__

    def cause_of(self):
        """The exception the error was raised from."""
        return self.__cause__

    def context_of(self):
        """The exception the error was raised in the context of."""
        return self.__context__

    def suppresses(self):
        """Whether the error hides the exception of its context."""
        return self.__suppress_context__
