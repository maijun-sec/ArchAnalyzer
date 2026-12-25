"""The classes that a factory builds at run time."""

import types


class BaseCase:
    """The base of the classes of the tests."""

    def setUp(self):
        self.ready = True


def specialize_class(cls, kind, base=None, **kwargs):
    """Builds one class of the tests at run time.

    The class it builds is given the attributes that the keyword
    arguments of the call sites name.
    """
    if base is None:
        base = BaseCase
    name = '{}_{}'.format(kind, cls.__name__)
    bases = (cls, base)
    specialized = types.new_class(name, bases)
    for attr, values in kwargs.items():
        value = values[kind]
        setattr(specialized, attr, value)
    return specialized


def split_frozen(cls, base=None, **kwargs):
    """Builds the two classes of the tests."""
    frozen = specialize_class(cls, 'Frozen', base, **kwargs)
    source = specialize_class(cls, 'Source', base, **kwargs)
    return frozen, source


def test_both(test_class, base=None, **kwargs):
    """Builds the two classes of the tests and hands them back."""
    return split_frozen(test_class, base, **kwargs)
