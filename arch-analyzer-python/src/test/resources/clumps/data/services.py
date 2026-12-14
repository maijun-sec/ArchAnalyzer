"""Three services that take the same three parameters."""

from data.models import Customer, Order, Product


class Billing:
    """The billing of the orders."""

    def handle(self, order, customer, product):
        """Handle one order."""
        return order.total


class Shipping:
    """The shipping of the orders."""

    def handle(self, order, customer, product):
        """Handle one order."""
        return order.total


class Support:
    """The support of the orders."""

    def handle(self, order, customer, product):
        """Handle one order."""
        return order.total


class Priced:
    """A type that says what its parameters are."""

    def price(self, order: Order, customer: Customer) -> float:
        """The price of an order."""
        return order.total
