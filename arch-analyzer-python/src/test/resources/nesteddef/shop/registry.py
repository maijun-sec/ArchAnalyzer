def helper(items):
    """The amount of every item of the list, counted.

    The body declares a class of its own, and the name of it is the name of
    a class of the project as well: the two are different classes.
    """
    class c:
        def label(self):
            return 2

        def amount(self):
            return 3

    return c.label() + c.amount()


def local(items):
    """A function that the body declares, with the name of a class."""
    def d():
        return 3

    return d()


def class_value():
    """The name is not a local definition here: it is the class of the project."""
    return c.amount()
