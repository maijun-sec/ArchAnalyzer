from unstable.Unstable import Unstable

"""The stable package: it depends on the unstable one and three packages
depend on it, so its instability is one divided by four.
"""


class Stable:
    """The type of the stable package."""

    unstable: Unstable = Unstable()

    def one(self) -> int:
        """Forwards to the one of the unstable package."""
        return self.unstable.one()
