"""The chain of the levels.

The depth of a type is the length of the longest path from the type to a
root of the inheritance tree, so a type without a parent has a depth of one.
Level6 therefore has a depth of seven and Level7 a depth of eight, and the
criterion of the rule is dit > 6.
"""


class Level0:
    """The root of the chain."""


class Level1(Level0):
    """One level deeper than the one before."""


class Level2(Level1):
    """One level deeper than the one before."""


class Level3(Level2):
    """One level deeper than the one before."""


class Level4(Level3):
    """One level deeper than the one before."""


class Level5(Level4):
    """One level deeper than the one before."""


class Level6(Level5):
    """One level deeper than the one before."""


class Level7(Level6):
    """One level deeper than the one before."""
