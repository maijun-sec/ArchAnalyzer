"""The consumer of the markers."""

from .marker import Marker


def build(requirement: str) -> Marker:
    """Builds a marker."""
    return Marker.__new__(Marker)
