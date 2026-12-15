from middleman.Target import Target

"""A type that only forwards.

Both members call exactly one method of another type and touch no data:
delegations = 2 and nom = 2. The criterion of the rule is nom >= 2 and
delegations >= nom - 1.
"""


class Forwarder:
    """The type that only forwards."""

    def first(self, target: Target) -> int:
        """Forwards to the first operation of the target."""
        return target.one()

    def second(self, target: Target) -> int:
        """Forwards to the second operation of the target."""
        return target.two()
