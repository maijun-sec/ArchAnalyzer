"""The jar of the sample."""

from .policy import DefaultPolicy


class Jar:
    """The jar that holds a policy."""

    def __init__(self, policy=None):
        if policy is None:
            policy = DefaultPolicy()
        self._policy = policy

    def refresh(self):
        """Writes the time on the policy that the jar holds."""
        self._policy._now = 1

    def check(self, item):
        """Asks the policy that the jar holds."""
        return self._policy.check(item)

    def sign(self, name):
        """Asks the policy for a signature that it may not have."""
        return self._policy.sign(name)

    def stamp(self):
        """Reads a mark that the policy may not have."""
        return self._policy.stamp
