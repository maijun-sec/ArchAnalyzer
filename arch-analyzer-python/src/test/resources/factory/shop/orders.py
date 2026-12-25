"""The classes that read the attributes a factory gives."""

from .workshop import test_both


def importer(name, globals=None, locals=None, fromlist=(), level=0):
    """The stand-in for the builtin that imports a module."""
    return name


IMPORTER = {'Frozen': importer, 'Source': importer}


class Order:
    """The class that calls the attribute that the factory gives."""

    def place(self):
        return self.__import__('shop.fake')


class SpecialOrder(Order):
    """The class that the factory builds a class from."""


(Frozen_SpecialOrder,
 Source_SpecialOrder
) = test_both(SpecialOrder, __import__=IMPORTER)
