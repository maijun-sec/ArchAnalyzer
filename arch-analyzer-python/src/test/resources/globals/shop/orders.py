"""The orders of the shop."""

from config.limits import LIMIT

BUDGET = 100


class Order:
    """An order of the shop."""

    def __init__(self, total: float):
        self.total = total

    def check(self) -> bool:
        """Checks the order against the limit of the project."""
        return self.total <= LIMIT

    def with_limit(self, LIMIT: int) -> int:
        """A body whose own parameter hides the variable of the project."""
        LIMIT = LIMIT + 1
        return LIMIT


class Budget:
    """The budget of the shop."""

    def __init__(self, spent: float):
        self.spent = spent

    def remaining(self) -> float:
        """The money that is left of the budget."""
        return BUDGET - self.spent
