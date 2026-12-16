"""The code that means one of the two classes."""

from . import third
from .second.models import Requirement


def read(text: Requirement):
    """Reads the attribute of the class the import binds."""
    req = Requirement(text)
    return req.url


def read_widget(text: third.Widget):
    """Reads the attribute of the class the qualified name names."""
    return text.size
