"""The code that calls the members of another module."""

from . import helpers
from data import Tile


def make(name):
    tile = helpers.build_tile(name)
    other = helpers.Tile(name)
    again = Tile(name)
    made = helpers.build(name)
    return tile, other, again, made


def missing(name):
    return helpers.absent(name)
