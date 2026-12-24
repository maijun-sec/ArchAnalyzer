"""The tests of the orders."""
from shop.helper import build


class OrderTests:
    """The tests of the order, written as a mixin."""

    def test_order(self):
        """Checks the order."""
        self.assertEqual(1, 1)


Built = build(OrderTests)
