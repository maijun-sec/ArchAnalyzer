"""The data model of the shop."""


class Product:
    """Something that the shop sells."""

    def __init__(self, sku: str, price: float):
        self.sku = sku
        self.price = price
