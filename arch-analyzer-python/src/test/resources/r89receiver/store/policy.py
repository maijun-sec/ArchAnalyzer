"""The policy of the sample."""


class Policy:
    """The policy that the jar holds."""

    def check(self, item):
        """Checks an item against the policy."""
        return item


class DefaultPolicy(Policy):
    """The policy that the jar builds when it is given none."""

    def expired(self, item):
        """Tells whether the item expired at the time the jar wrote."""
        if item.is_expired(self._now):
            return True
        return False
