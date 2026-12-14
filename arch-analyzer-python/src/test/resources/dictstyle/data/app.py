"""A caller that reaches into the state of an order by the dictionary of it."""

from data.order import Order


class App:
    """The application that stamps the orders."""

    def stamp(self, order: Order) -> str:
        """Write a mark on the order and read it back."""
        order.__dict__["stamp"] = "now"
        return order.__dict__["stamp"]

