"""The functions that read the metadata the language writes on them."""


class Callback:
    """The callback: the object whose metadata a helper reads."""


def read(given):
    """Reads the metadata the interpreter writes on the object."""
    return (given.__code__, given.__globals__, given.__defaults__,
            given.__kwdefaults__, given.__closure__)


def use():
    """Hands a callback to the helper."""
    callback = Callback()
    return read(callback)
