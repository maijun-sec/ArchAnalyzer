"""The application of the project."""

import shop


def run(values):
    """Runs the shop."""
    helped = shop.helper(values)
    listed = list(values)
    native = shop.native_thing(values)
    return helped, listed, native
