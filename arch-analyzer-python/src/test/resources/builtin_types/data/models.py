"""The types of the application."""


class Item:
    """Something the application keeps."""

    def __init__(self, sku: str):
        self.sku = sku


class ValueError(Exception):
    """The error of the application, and not the one of the language."""
