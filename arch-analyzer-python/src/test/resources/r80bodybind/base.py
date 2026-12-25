# -*- coding: utf-8 -*-
"""The classes that the bodies of the sample hold."""


class Widget:
    """A widget of the shop."""

    def __init__(self, name):
        self.name = name

    def label(self):
        """The label of the widget."""
        return self.name


class Product:
    """A product of another module that carries the same simple name
    as the class that a body of the sample declares."""

    ready = False
