"""The classes that derive from a base class of another module."""

import abc
import typing
from typing import Any, Generic, TypeVar

from . import models

RT = TypeVar("RT")
CT = TypeVar("CT")

# The name stands for a type of the standard library.
StdMapping = typing.MutableMapping


class Qualified(abc.ABC):
    """A base class of the standard library, written with its module."""


class Parameterized(Generic[RT, CT]):
    """A generic base class, written with its type arguments."""


class OfProject(models.Base):
    """A base class of the project, written with its module."""


class Caller(models.Base):
    """A class that calls a method of the class it derives from."""

    def greet_loudly(self) -> str:
        return self.greet().upper()


class OfAlias(StdMapping):
    """A base class that stands for a type of another module."""


class OfBuiltin(list[Any]):
    """A base class of the standard library, written with its argument."""


try:
    from collections.abc import MutableSet
except ImportError:
    from collections import MutableSet


class OfConditional(MutableSet):
    """A base class whose module imports it in a block."""


class Missing(MissingBase):
    """A base class that no module of the project holds."""
