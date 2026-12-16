"""The code that calls the members of the classes."""

from data.bag import Bag
from data.plain import Plain


def use(bag: Bag, plain: Plain):
    """Reads the bag and the plain thing."""
    value = bag.get("a")
    missing = plain.missing()
    return value, missing
