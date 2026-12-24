"""The canvas that closes a shape."""
from gallery.shapes import Circle, Square


def build(shape):
    """Builds the class of the canvas at run time."""
    return type('Canvas', (shape,), {})


class SquareCanvas(Square):
    """The canvas of the square: it closes a shape it does not hold."""

    def test_close(self):
        """Closes the shape."""
        self.close()


BuiltOfCircle = build(Circle)
BuiltOfSquare = build(Square)
