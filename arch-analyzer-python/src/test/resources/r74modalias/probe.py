"""The names that stand for a module of the project."""

from helper import load

mod = load('shop.base')


class Derived(mod.Base):
    """A class that derives from a class of a module."""


class Local:
    """A class of the module."""

    def restore(self, state):
        """Restores the element."""
        self.__setstate__(state)


def setup():
    """Bind a name of the module to a module."""
    global other
    other = load('shop.base')


class Derived2(other.Base):
    """A class that derives from a class of the module of the name."""


def build(state):
    """Builds an element of the module and restores it."""
    element = mod.Base()
    element.__setstate__(state)
