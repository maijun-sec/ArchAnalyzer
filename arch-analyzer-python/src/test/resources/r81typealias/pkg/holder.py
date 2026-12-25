# -*- coding: utf-8 -*-
"""The type alias that a class body declares."""


class Holder:
    """A class that declares a type alias."""

    type Alias = dict

    def alias(self):
        """The alias that the body of the class declares is an
        attribute of the class."""
        return Holder.Alias

    def build(self):
        """The alias that the body of a class that a body declares is an
        attribute of that class."""
        class Parent:
            type TA1 = dict

        return Parent.TA1
