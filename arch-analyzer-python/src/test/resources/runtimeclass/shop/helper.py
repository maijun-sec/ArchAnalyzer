"""The helper that builds the class of the tests at run time."""
import types

from shop.checks import Checks


def specialize(test_class, kind, base=None):
    """Builds a class of the tests out of a mixin and a class of the tests."""
    if base is None:
        base = Checks
    bases = (test_class, base)
    return types.new_class('Built' + kind, bases)


def split(test_class, base=None):
    """Builds the class of the tests."""
    return specialize(test_class, 'One', base)


def build(test_class):
    """Builds the class of the tests."""
    return split(test_class)
