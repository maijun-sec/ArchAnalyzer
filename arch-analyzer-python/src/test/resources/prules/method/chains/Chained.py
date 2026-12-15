"""The type the chain of calls walks over."""


class Leaf:
    """The leaf of the chain."""

    def next(self) -> "Leaf":
        """The next link of the chain."""
        return self

    def value(self) -> int:
        """The value at the end of the chain."""
        return 1


class Chained:
    """The type that walks the chain."""

    def __init__(self, leaf: Leaf) -> None:
        """Holds the leaf that the chain walks over."""
        self.leaf = leaf

    def length(self) -> int:
        """Walks a chain of six calls.

        The chain is seven links long: the six calls of next and the call of
        value at the end of it. The criterion of the rule is chain_length >= 5.
        """
        result = self.leaf.next().next().next().next().next().next().value()
        return result
