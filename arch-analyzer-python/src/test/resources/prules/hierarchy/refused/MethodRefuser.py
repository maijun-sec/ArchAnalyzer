from refused.MethodParent import MethodParent

"""The child that inherits the operations of its parent and uses none of them.

ancestors = 1, inherited_members = 1 and inherited_refused = 1. The share
of the inherited members that are neither used nor overridden is 1.0, and the
criterion of the rule is ancestors >= 1 and inherited_members > 0 and
inherited_refused / inherited_members > 0.5.
"""


class MethodRefuser(MethodParent):
    """The child that uses none of the operations of its parent."""

    def own(self) -> int:
        """The one operation of the child."""
        return 2
