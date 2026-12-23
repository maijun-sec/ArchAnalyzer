class Order:
    """An order of the shop."""

    def total(self):
        """The total of the order, with a definition of its own.

        The definition is a member of the class, and the body of it is a
        body of its own: it reads the names that the body that holds it
        binds, and it counts its own decisions.
        """
        subtotal = 0

        def add_line(price):
            if price > 0:
                return price + subtotal + tax()
            return 0

        return add_line(10)


def helper():
    """A function of the module, with a definition of its own."""
    def inner():
        return leaf()

    return inner()


def leaf():
    """A function of the module that the nested definition calls."""
    return 1


def tax():
    """A function of the module that the nested definition calls."""
    return 2
