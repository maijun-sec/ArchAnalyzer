"""A caller that hands objects over to members that do not say what they take."""

from data.models import Order, Other


class Service:
    """A service that prices the orders."""

    def price_of(self, order):
        """Read the price of the order that was handed over."""
        return order.total

    def name_of(self, item):
        """Read the name of the thing that was handed over."""
        return item.name


class App:
    """The application that uses the service."""

    def run(self):
        """Hand an order over to the service."""
        order = Order(3.0)
        service = Service()
        return service.price_of(order)

    def run_again(self):
        """Hand two different things over to the same member."""
        service = Service()
        return service.name_of(Order(1.0)) + service.name_of(Other("a name"))
