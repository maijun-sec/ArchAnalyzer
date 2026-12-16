"""The code that reads attributes the classes answer at run time."""

from .proxy import Proxy


def read(proxy: Proxy):
    """Reads an attribute the class does not declare."""
    return proxy.missing
