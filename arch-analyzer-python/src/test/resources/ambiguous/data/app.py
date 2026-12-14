"""Two functions of the project carry the same name."""

from data.models import Product


def build_product(price: float) -> Product:
    """Build a product of the application."""
    return Product(price)


class App:
    """The application that prices the products."""

    def price_of_built(self) -> float:
        """Read the price of a product that a function of the module built."""
        product = build_product(1.5)
        return product.price

    def make_product(self) -> Product:
        """Build a product of the application."""
        return Product(2.5)

    def price_of_made(self) -> float:
        """Read the price of a product that a method of this class built."""
        product = self.make_product()
        return product.price
