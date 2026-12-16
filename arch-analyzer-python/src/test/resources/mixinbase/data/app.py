"""The code that calls the members of the shapes."""

from data.plain import Plain
from data.shapes import ShapeMixin


def use(shape: ShapeMixin, plain: Plain):
    """Reads a member of the mixin and a member of the plain thing."""
    label = shape.label
    missing = plain.missing()
    return label, missing
