"""The code that calls the hashes of the shop."""

from . import hashes


def run(data):
    """Runs the data through the hash of the shop."""
    # The module binds the hash under the name of the algorithm, and the
    # call reaches the global that the module holds under it.
    return hashes.md5(data)
