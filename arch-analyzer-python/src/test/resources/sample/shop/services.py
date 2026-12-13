"""The services of the shop."""

from shop.models import Customer, Order


class OrderService:
    """Everything the shop does with an order.

    The class grew one responsibility at a time: it registers the orders, it
    checks them, it prices them, it reserves them, it delivers them, it
    cancels them, it refunds them and it reports them. Every one of those
    responsibilities reaches into the orders and the customers of the shop,
    and none of them shares anything with the others.
    """

    def __init__(self, orders: list, customers: list):
        self.orders = orders
        self.customers = customers
        self.problems = []
        self.prices = []
        self.reserved = []
        self.delivered = []
        self.cancelled = []
        self.refunded = []
        self.reported = []

    def register(self, order: Order, customer: Customer) -> bool:
        """Adds an order to the book of the shop."""
        price = order.product.price
        quantity = order.quantity
        stock = order.product.stock
        paid = order.paid
        credit = customer.credit
        city = customer.city
        if price <= 0:
            return False
        if quantity <= 0:
            return False
        if stock < quantity:
            return False
        if paid:
            return False
        if credit < 0:
            return False
        if city == "blocked":
            return False
        self.orders.append(order)
        return True

    def check(self, order: Order, customer: Customer) -> bool:
        """Checks that an order may be processed at all."""
        total = order.total
        quantity = order.quantity
        price = order.product.price
        name = customer.name
        city = customer.city
        credit = customer.credit
        if total <= 0:
            return False
        if quantity <= 0:
            return False
        if price <= 0:
            return False
        if name == "":
            return False
        if city == "blocked":
            return False
        if credit < 0:
            return False
        self.problems.append(order)
        return True

    def price(self, order: Order, customer: Customer) -> bool:
        """Prices an order with the rules of the shop."""
        price = order.product.price
        stock = order.product.stock
        quantity = order.quantity
        total = order.total
        credit = customer.credit
        city = customer.city
        if price <= 0:
            return False
        if stock < quantity:
            return False
        if quantity <= 0:
            return False
        if total <= 0:
            return False
        if credit < 0:
            return False
        if city == "blocked":
            return False
        self.prices.append(order)
        return True

    def reserve(self, order: Order, customer: Customer) -> bool:
        """Reserves the goods of an order."""
        quantity = order.quantity
        stock = order.product.stock
        paid = order.paid
        total = order.total
        credit = customer.credit
        city = customer.city
        if quantity <= 0:
            return False
        if stock < quantity:
            return False
        if paid:
            return False
        if total <= 0:
            return False
        if credit < 0:
            return False
        if city == "blocked":
            return False
        self.reserved.append(order)
        return True

    def deliver(self, order: Order, customer: Customer) -> bool:
        """Delivers an order to its customer."""
        paid = order.paid
        quantity = order.quantity
        total = order.total
        stock = order.product.stock
        name = customer.name
        email = customer.email
        if not paid:
            return False
        if quantity <= 0:
            return False
        if total <= 0:
            return False
        if stock < quantity:
            return False
        if name == "":
            return False
        if email == "":
            return False
        self.delivered.append(order)
        return True

    def cancel(self, order: Order, customer: Customer) -> bool:
        """Cancels an order that was not paid for."""
        paid = order.paid
        total = order.total
        quantity = order.quantity
        credit = customer.credit
        city = customer.city
        email = customer.email
        if paid:
            return False
        if total <= 0:
            return False
        if quantity <= 0:
            return False
        if credit < 0:
            return False
        if city == "blocked":
            return False
        if email == "":
            return False
        self.cancelled.append(order)
        return True

    def refund(self, order: Order, customer: Customer) -> bool:
        """Gives the money of a cancelled order back."""
        total = order.total
        price = order.product.price
        quantity = order.quantity
        paid = order.paid
        credit = customer.credit
        name = customer.name
        if total <= 0:
            return False
        if price <= 0:
            return False
        if quantity <= 0:
            return False
        if not paid:
            return False
        if credit < 0:
            return False
        if name == "":
            return False
        self.refunded.append(order)
        return True

    def report(self, order: Order, customer: Customer) -> bool:
        """Writes the order down in the report of the day."""
        quantity = order.quantity
        total = order.total
        sku = order.product.sku
        name = customer.name
        city = customer.city
        email = customer.email
        if quantity <= 0:
            return False
        if total <= 0:
            return False
        if sku == "":
            return False
        if name == "":
            return False
        if city == "blocked":
            return False
        if email == "":
            return False
        self.reported.append(order)
        return True
