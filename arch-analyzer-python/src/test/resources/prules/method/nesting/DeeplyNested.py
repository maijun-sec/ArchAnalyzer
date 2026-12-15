"""A method with four levels of nesting.

max_nesting = 4, and the criterion of the rule is max_nesting >= 3.
"""


class DeeplyNested:
    """The type with the deeply nested method."""

    def nested(self, value: int) -> int:
        """The method with the four levels of nesting."""
        if value > 0:
            if value > 1:
                if value > 2:
                    if value > 3:
                        return 4
        return 0
