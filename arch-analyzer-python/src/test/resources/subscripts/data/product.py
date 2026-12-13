"""The products of the application."""


class Product:
    """Something that the application sells."""

    def __init__(self, sku: str, price: float = 1.0):
        self.sku = sku
        self.price = price
