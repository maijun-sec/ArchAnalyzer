"""The helpers of another module."""

from functools import partial


class Tile:
    """A tile of a map."""

    def __init__(self, name):
        self.name = name

    def label(self):
        return self.name


def _make_tile(name):
    """Builds a tile of a map."""
    return Tile(name)


def build_tile(name):
    """Builds a tile of a map."""
    return Tile(name)


build = partial(_make_tile)
