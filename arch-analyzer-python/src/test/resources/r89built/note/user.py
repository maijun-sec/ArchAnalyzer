"""The user of the sample."""

from .text import maker


class User:
    """The user that holds a text."""

    def __init__(self, label=None):
        if label is None:
            label = maker("hello")
        self.label = label
