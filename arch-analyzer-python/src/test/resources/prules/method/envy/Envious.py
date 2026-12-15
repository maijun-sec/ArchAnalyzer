from envy.Bag import Bag

"""A method that cares more about the bag than about its own class.

It reads six attributes of another class and none of its own: atfd = 6,
fdp = 1 and laa = 0. The criterion of the rule is fdp <= 5 and
atfd > 5 and laa < 0.333.
"""


class Envious:
    """The class that envies the bag."""

    def total(self, bag: Bag) -> int:
        """The sum of the six attributes of the bag."""
        result = bag.one + bag.two + bag.three + bag.four + bag.five + bag.six
        return result
