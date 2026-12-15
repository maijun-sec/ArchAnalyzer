"""Two members that write the same five lines.

The block of five lines is written twice, so the duplication is ten lines
and the criterion of the rule is dup_lines >= 10.
"""


class CopyPaste:
    """The type that writes the same lines twice."""

    def first(self, start: int) -> int:
        """The first copy of the block."""
        one = start + 1
        two = one + 1
        three = two + 1
        four = three + 1
        five = four + 1
        return five

    def second(self, start: int) -> int:
        """The second copy of the block."""
        one = start + 1
        two = one + 1
        three = two + 1
        four = three + 1
        five = four + 1
        return five
