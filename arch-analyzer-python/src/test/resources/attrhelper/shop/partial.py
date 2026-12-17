"""The partial call of the shop."""


def _partial_new(cls, func, /, *args, **keywords):
    """Builds the object of the partial call."""
    # The call builds an object of the class, and the attributes written
    # on it are the instance attributes of the class.
    self = object.__new__(cls)
    self.func = func
    self.args = args
    self.keywords = keywords
    return self


class Partial:
    """A partial call of the shop."""

    # The class takes its constructor from the function of the module.
    __new__ = _partial_new

    def call(self):
        """Calls the function of the partial call."""
        return self.func()
