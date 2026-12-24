"""The orders of the shop."""


class Checks:
    """The checks of the order."""

    def assertEqual(self, left, right):
        """Checks that the two values are the same."""
        return left == right


class OrderTests(Checks):
    """The tests of the order."""

    def test_order(self):
        """Checks the order."""
        class Helper:
            """A helper of the test."""

            def run(helper, value):
                """Runs the helper."""
                self.assertEqual(value, 1)

        def check(value):
            """Checks the value."""
            self.assertEqual(value, 2)
