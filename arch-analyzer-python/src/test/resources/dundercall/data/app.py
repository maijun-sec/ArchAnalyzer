"""The code that uses the order."""

from data.order import Order


def use(order: Order) -> None:
    """Calls a member that the order does not hold."""
    order.missing()
