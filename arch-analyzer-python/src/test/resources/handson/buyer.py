"""A module that calls the members that the shop hands on."""

import shop


def open_order(name):
    """Opens the order with the context of the shop."""
    return shop.open(name)


def make_pipe(duplex=False):
    """Makes a pipe with the context of the shop."""
    return shop.pipe(duplex)
