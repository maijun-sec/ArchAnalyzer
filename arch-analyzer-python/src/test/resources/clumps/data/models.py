"""The types of the application."""


class Order:
    """An order of the application."""

    def __init__(self, total: float):
        self.total = total


class Customer:
    """A customer of the application."""

    def __init__(self, name: str):
        self.name = name


class Product:
    """A product of the application."""

    def __init__(self, name: str):
        self.name = name
