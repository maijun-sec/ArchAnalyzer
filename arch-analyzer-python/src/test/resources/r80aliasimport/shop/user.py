"""The user of the shop."""

from shop import interps


def run():
    """A queue for the user."""
    return interps.create_queue(1)
