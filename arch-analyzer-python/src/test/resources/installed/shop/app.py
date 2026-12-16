"""The code that names a model of the project by the name it is installed under."""

from shop.models import Order


def total(order: Order) -> int:
    """The total of the order."""
    return order.total
