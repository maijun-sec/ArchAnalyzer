from refused.RichParent import RichParent

"""The child that uses nothing of its parent.

ancestors = 1, inherited_fields = 1, inherited_used = 0 and
inherited_ops_used = 0. The criterion of the rule is ancestors >= 1 and
inherited_fields > 0 and inherited_used == 0 and inherited_ops_used == 0.
"""


class Refuser(RichParent):
    """The child that uses nothing of its parent."""

    def own(self) -> int:
        """The one operation of the child."""
        return 2
