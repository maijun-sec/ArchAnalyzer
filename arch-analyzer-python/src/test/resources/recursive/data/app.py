"""Two variables that call each other, next to a call that resolves."""

from data.models import Product


class App:
    """The application that prices the products."""

    def price_of_pair(self) -> float:
        """Read a price through two variables that call each other."""
        first = second.build()
        second = first.make()
        return first.price

    def price_of_made(self) -> float:
        """Read a price through a call that says what it returns."""
        product = self.make_product()
        return product.price

    def price_of_ellipsis(self) -> float:
        """Read a price through a call whose argument says nothing."""
        product = self.make_product(...)
        return product.price

    def build(self) -> "App":
        """Build the application."""
        return self

    def make(self) -> "App":
        """Make the application."""
        return self

    def make_product(self, price: float = 1.5) -> Product:
        """Build a product of the application."""
        return Product(price)
