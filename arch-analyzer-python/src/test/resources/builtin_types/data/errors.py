"""The errors of the application."""


class OrderError(ValueError):
    """An order that cannot be made.

    The base class is the one of the language: Python keeps its exceptions
    in the interpreter, and no model of a project can hold them.
    """
