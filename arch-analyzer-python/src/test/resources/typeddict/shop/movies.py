"""The movies of the shop."""

from typing import TypedDict


class Movie(TypedDict):
    """A movie of the shop."""

    name: str
    year: int


class Cart(TypedDict):
    """The cart of the shop."""

    movie: Movie
    total: float


class Shelf:
    """A shelf of the shop."""

    owner: str