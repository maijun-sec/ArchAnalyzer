# -*- coding: utf-8 -*-
"""The names that a body binds."""
from base import Widget


class Factory(Widget):
    """The factory of the widgets."""

    def build(self):
        """A class that the body declares holds the attribute that the
        body writes on its name."""
        class Product:
            def __init__(self):
                Product.ready = False

            def is_ready(self):
                return Product.ready

        return Product().is_ready()
