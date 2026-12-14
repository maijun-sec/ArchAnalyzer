"""The types of the application."""


class Order:
    """An order of the application."""

    def __init__(self, total: float):
        self.total = total


class Other:
    """Another thing the application knows."""

    def __init__(self, name: str):
        self.name = name
