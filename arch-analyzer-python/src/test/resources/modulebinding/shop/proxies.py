"""A module whose base class is built at run time."""


class Proxy:
    """The base of the proxies."""

    def call(self, method):
        """Calls the method."""
        return method


def make_proxy_type(name):
    """Builds a proxy class of the given name."""
    return type(name, (Proxy,), {})


# The name stands for a class that the module builds at run time, and the
# model holds no name for it.
BaseProxy = make_proxy_type("BaseProxy")


class ListProxy(BaseProxy):
    """A proxy of a list."""

    def extend(self, values):
        """Extends the proxy."""
        return values
