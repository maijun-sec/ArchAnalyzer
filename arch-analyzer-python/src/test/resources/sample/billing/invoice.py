"""The billing of the shop."""

from shop.models import Customer, Order, Product


class Invoice:
    """The invoice of an order."""

    def __init__(self, number: str, order: Order, customer: Customer, product: Product,
                 tax: float, currency: str, issued: str):
        self.number = number
        self.order = order
        self.customer = customer
        self.product = product
        self.tax = tax
        self.currency = currency
        self.issued = issued

    def amount(self) -> float:
        """The amount of the invoice."""
        total = self.order.recalculate()
        return total * (1 + self.tax)
