"""The type variables of the project."""

import typing

from . import other


class TypeVar:
    """A type variable of the project."""

    def __init__(self, name: str) -> None:
        """Holds the name."""
        self.name = name


_T = typing.TypeVar("_T")


def use(arg: _T) -> None:
    """Writes on the type variable."""
    arg.__override__ = True


def build(name: str) -> None:
    """Builds a type variable and writes on it."""
    var = typing.TypeVar(name)
    var.__infer_variance__ = True


def widget(w: other.Widget) -> str:
    """Reads a member of a class of the project."""
    return w.name
