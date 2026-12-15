"""A type with members that nobody calls.

nom = 8 and unused_members = 8. The criterion of the rule is nom >= 8 and
unused_members >= 5.
"""


class Speculative:
    """The type with the members that nobody calls."""

    def member1(self) -> int:
        """The member number 1."""
        return 1

    def member2(self) -> int:
        """The member number 2."""
        return 2

    def member3(self) -> int:
        """The member number 3."""
        return 3

    def member4(self) -> int:
        """The member number 4."""
        return 4

    def member5(self) -> int:
        """The member number 5."""
        return 5

    def member6(self) -> int:
        """The member number 6."""
        return 6

    def member7(self) -> int:
        """The member number 7."""
        return 7

    def member8(self) -> int:
        """The member number 8."""
        return 8

