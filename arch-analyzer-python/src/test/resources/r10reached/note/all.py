"""The module that takes the text from a star import."""

from .text import *


class Builder:
    """The builder that holds a text."""

    def __init__(self):
        self.text = Text()
