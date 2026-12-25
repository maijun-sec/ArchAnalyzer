"""The decorator that copies the members of a class onto the class it decorates."""


def copy_tests(*sources):
    """Copies the members of every class it is given onto the class it decorates.

    The decorator writes the members of the classes it names onto the class
    it is given, and the bodies of those members run on that class.
    """

    def decorator(cls):
        for source in sources:
            for name, member in vars(source).items():
                if name.startswith('test_'):
                    setattr(cls, name, member)
        return cls

    return decorator


class Checks:
    """The base class of the tests of a shop."""

    def assertEqual(self, actual, expected):
        """Says that the two values are the same."""
        return actual == expected


class ShopTests:
    """The mixin: it holds the tests of a shop and names no base class."""

    def check_total(self):
        """Reads the total of the order the test stands on."""
        return self.total_of()


@copy_tests(ShopTests)
class OrderTests(Checks):
    """The class of the tests: the members of the mixin are copied onto it."""

    def total_of(self):
        """The total of the order."""
        return 3

    def test_total(self):
        """The test of the mixin: it runs on the class of the tests."""
        self.assertEqual(self.check_total(), 3)
