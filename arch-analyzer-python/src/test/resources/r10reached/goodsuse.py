"""The module that takes the goods from the package."""

from goods import Goods


class Merchant:
    """The merchant that holds a good."""

    def __init__(self):
        self.good = Goods()
