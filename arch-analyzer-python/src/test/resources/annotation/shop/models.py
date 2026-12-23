"""The models of the shop."""

from typing import Callable, Self, TypeVar, Union


class Order:
    """An order of the shop."""

    def __init__(self, number: str, total: float) -> None:
        """The order of the shop."""
        self.number = number
        self.total = total


class Customer:
    """A customer of the shop."""

    def __init__(self, name: str) -> None:
        """The customer of the shop."""
        self.name = name


T = TypeVar("T", bound=Order)


class Line:
    """A line of an order."""

    def __init__(self, order: "Order", customer: Union[Order, Customer]) -> None:
        """The line of an order."""
        self.order = order
        self.customer = customer


class Basket:
    """A basket of the shop."""

    def __init__(self, item: T) -> None:
        """The basket of the shop."""
        self.item = item


class Registry:
    """The registry of the shop."""

    def __init__(self, factory: Callable[[Order], Customer],
                 catalog: dict[str, Order | None]) -> None:
        """The registry holds the factory and the catalog."""
        self.factory = factory
        self.catalog = catalog

    def copy(self) -> Self:
        """A copy of the registry.

        The name says the class that holds the method, and the class is
        what the name stands for there.
        """
        return Registry(self.factory, self.catalog)


class a:
    """A class whose name is the name of a literal.

    The name of the class is the name of the string that the function
    below renders. The frontend must not take the literal for the class:
    the receiver of the call is a string of the standard library, and the
    model holds no member of it.
    """

    def value(self) -> int:
        """The value of the class."""
        return 1


def render() -> str:
    """Renders a literal.

    The member "format" belongs to the string of the standard library, and
    its absence from the model is not a gap in the model.
    """
    return 'a'.format()
