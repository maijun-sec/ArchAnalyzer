from sibling.Base import Base

"""The first of the two siblings.

The body below is written twice, once in each sibling: the duplication
between the siblings is at least ten lines, so the criterion of the rule
is dup_lines_sibling >= 10.
"""


class SiblingOne(Base):
    """The first of the two siblings."""

    def compute(self, start: int) -> int:
        """The body that both siblings write."""
        one = start + 1
        two = one + 1
        three = two + 1
        four = three + 1
        five = four + 1
        six = five + 1
        seven = six + 1
        eight = seven + 1
        nine = eight + 1
        return nine
