"""The sample of the ground truth of the measures.

Every number of this file can be counted by hand, and the test of the
measures compares the numbers of the tool with them. The file is small on
purpose: a value that cannot be checked with a pencil is a value that
cannot be trusted.
"""


class Shop:
    """The shop of the sample."""

    shared = 0

    def __init__(self, goods: Goods, limit: int):
        self.open = 0
        self.closed = 0
        self._secret = 0
        self.__hidden = 0

    def price(self, goods: Goods, limit: int) -> int:
        result = self.open
        if goods.count > limit:
            if goods.weight > 0:
                result = result + goods.price
            else:
                result = result - 1
        else:
            result = 0
        return result

    def count(self) -> None:
        self.closed = self.closed + 1

    @property
    def get_open(self) -> int:
        return self.open

    @staticmethod
    def add(left: int, right: int) -> int:
        return left + right


class Goods:
    """The goods of the shop."""

    def __init__(self) -> None:
        self.count = 0
        self.weight = 0
        self.price = 0

    def total(self, shipping: int) -> int:
        return self.price + shipping
