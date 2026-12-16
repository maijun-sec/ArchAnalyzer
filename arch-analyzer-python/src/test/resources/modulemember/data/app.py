"""The code that calls the members of the two modules."""

from . import alpha
from . import beta


def run():
    """Calls the function of both modules."""
    return alpha.build(1) + beta.build(1)
