"""The data model of the shop."""


class Product:
    """Something that the shop sells."""

    def __init__(self, sku: str, price: float, stock: int = 0):
        self.sku = sku
        self.price = price
        self.stock = stock

    @property
    def label(self) -> str:
        return self.sku

    def in_stock(self) -> bool:
        return self.stock > 0


class Customer:
    """Somebody who buys from the shop."""

    def __init__(self, name: str, email: str, city: str = "unknown"):
        self.name = name
        self.email = email
        self.city = city
        self.orders = []
        self.credit = 0

    @property
    def label(self) -> str:
        return self.name

    def credit_limit(self) -> float:
        return self.credit * 100


class Order:
    """An order that a customer placed."""

    def __init__(self, customer: Customer, product: Product, quantity: int):
        self.customer = customer
        self.product = product
        self.quantity = quantity
        self.total = 0.0
        self.paid = False

    def recalculate(self) -> float:
        self.total = self.product.price * self.quantity
        return self.total
