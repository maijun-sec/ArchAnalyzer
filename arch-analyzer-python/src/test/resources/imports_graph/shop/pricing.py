"""The pricing of the shop."""

from .models import Product


def price_of(product: Product) -> float:
    """The price of a product."""
    return product.price
