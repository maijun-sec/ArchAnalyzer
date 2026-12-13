"""The summary of the shop.

The summary names a type of the shop in the signature of its function and
calls nothing. The dependency of the package of the reports on the package
of the shop is the import itself.
"""

from shop.models import Product


def summarize(product: Product) -> str:
    """A line about the product."""
    return product.sku
