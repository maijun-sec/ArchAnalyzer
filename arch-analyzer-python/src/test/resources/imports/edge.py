"""The shapes of the imports that Python has."""

from __future__ import annotations

# The orders are kept in collections, so the module of the collections is there.
import collections
import os.path
import xml.sax as sax
from collections import OrderedDict
from json import *


class Edge:
    """A class that uses what it imports."""

    def where(self) -> str:
        """The directory the program runs in."""
        return os.getcwd()

    def parse(self, source: str):
        """Parses a source with the parser of the standard library."""
        return sax.parseString(source)

    def ordered(self):
        """The orders of the day, in the order they were placed."""
        return OrderedDict()

    def helper(self) -> int:
        """A helper that imports what it needs and does not use it."""
        import shutil
        return 1
