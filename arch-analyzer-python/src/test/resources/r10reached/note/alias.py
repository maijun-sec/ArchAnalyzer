"""The module that names the text by an alias."""

from .text import Text

Alias = Text


class Builder:
    """The builder that holds a text."""

    def __init__(self):
        self.text = Alias()
