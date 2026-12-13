"""The modern syntax of Python, in one module.

A comprehension and a match statement are both ordinary Python today: the
extractor has to read every one of them.
"""


class Basket:
    def __init__(self, items):
        self.items = items

    def discounted(self, rate):
        """The prices of the items after the discount."""
        return [item.price * rate for item in self.items if item.price > 0]

    def first(self, kind):
        match kind:
            case "book":
                return self.items[0]
            case "other":
                return None
            case _:
                return self.items[-1]
