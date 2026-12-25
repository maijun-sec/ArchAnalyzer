"""The orders of the shop.

The classes of this module read the metadata that the machinery of the
standard library writes on them.  The source writes that metadata down
nowhere: the decorator of the data classes, the factory of the typed
dictionaries and the marker of typing write it on the class at run time.
"""

from dataclasses import dataclass
from enum import IntEnum
from typing import Generic, TypedDict, TypeVar, no_type_check


T = TypeVar("T")


@dataclass
class Order:
    """An order of the shop: the decorator of the data classes builds it."""

    number: str
    total: float

    def fields(self):
        """Reads the fields the machinery writes on the class."""
        return Order.__dataclass_fields__

    def parameters(self):
        """Reads the parameters the machinery writes on the class."""
        return Order.__dataclass_params__

    def names(self):
        """Reads the names the machinery writes for the pattern matching."""
        return Order.__match_args__

    def instance_names(self):
        """Reads the names from an instance of the class."""
        return Order("A-1", 10.0).__match_args__


@dataclass(match_args=False)
class Draft:
    """The draft of an order.

    The decorator is told not to write the names that the pattern
    matching of the language uses, and the class holds none of them.
    """

    number: str

    def fields(self):
        """Reads the fields the machinery writes on the class."""
        return Draft.__dataclass_fields__

    def names(self):
        """Reads the names that the class does not hold."""
        return Draft.__match_args__


class Level(IntEnum):
    """A level of the shop: the machinery of the enum builds it."""

    LOW = 1
    HIGH = 2

    def members(self):
        """Reads the map of the members the machinery writes on the class."""
        return Level.__members__


@no_type_check
class Plain:
    """A class that the marker of typing tells the checkers to leave."""

    name: str

    def marker(self):
        """Reads the marker the decorator writes on the class."""
        return Plain.__no_type_check__


class Shelf:
    """A shelf of the shop."""

    owner: str

    def box(self):
        """Reads the metadata of the typed dictionary the body builds."""
        class Cart(TypedDict, Generic[T]):
            """The cart of the shelf."""

            movie: T

        class CartBox(Cart[int]):
            """The box of the shelf.

            The base class is written with the type arguments of the
            generic type, and the class it names is the cart above.
            """

            note: str

        return str(CartBox.__total__) + str(CartBox.__optional_keys__) \
            + str(CartBox.__required_keys__)
