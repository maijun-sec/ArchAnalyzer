from tradition.Parent import Parent

"""The child that only takes the behaviour over.

It replaces the one operation of the parent and adds none of its own:
noo_superclass = 1 and nnew = 0. The criterion of the rule is
noo_superclass >= 1 and nnew == 0.
"""


class Child(Parent):
    """The child that only takes the behaviour over."""

    def work(self) -> int:
        """The operation that the child takes over."""
        return 2
