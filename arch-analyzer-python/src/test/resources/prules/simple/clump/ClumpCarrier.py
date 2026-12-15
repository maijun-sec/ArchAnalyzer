from clump.Name import Name
from clump.Ratio import Ratio
from clump.Size import Size

"""A type that carries both groups in one signature.

It carries the pair Name and Ratio whole and the pair Name and Size whole,
so clump_params = 2. The criterion of the rule is clump_params >= 2.
"""


class ClumpCarrier:
    """The type that carries both groups."""

    def carry(self, name: Name, ratio: Ratio, size: Size) -> None:
        """Carries the three of the group."""
