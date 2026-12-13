"""The pricing rules of the shop."""

from shop.models import Customer, Order, Product


class PriceCalculator:
    """Computes the price of an order."""

    def __init__(self, discount: float = 0.0):
        self.discount = discount

    def price_of(self, order: Order, customer: Customer, product: Product) -> float:
        """The price of an order, with every rule of the shop applied."""
        price = order.product.price * order.quantity
        credit = customer.credit
        stock = product.stock
        paid = order.paid
        if price > 0:
            if credit > 0:
                if stock > 0:
                    if paid:
                        price = 0.0
                    else:
                        price = price - self.discount
                else:
                    price = price * 1.1
            else:
                price = price * 1.2
        else:
            price = 0.0
        return price
