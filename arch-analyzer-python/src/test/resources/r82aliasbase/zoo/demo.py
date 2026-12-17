"""The demo of the zoo."""

from zoo.animals import *


class CurvesTurtle(Pen):
    """A turtle of the demo.

    The base class comes from a name that the module of the animals
    binds to the class of the turtle: the name stands for the class.
    """

    def hilbert(self, size):
        """Draws a curve."""
        return self.draw()
