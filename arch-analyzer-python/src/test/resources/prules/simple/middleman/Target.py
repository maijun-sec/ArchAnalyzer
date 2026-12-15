"""The type the forwarder of the other file forwards to."""


class Target:
    """The type that is called."""

    def one(self) -> int:
        """The first operation of the type."""
        return 1

    def two(self) -> int:
        """The second operation of the type."""
        return 2
