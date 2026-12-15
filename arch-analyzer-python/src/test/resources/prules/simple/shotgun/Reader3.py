from shotgun.Shared import Shared

"""A type that reads two attributes of the shared one."""


class Reader3:
    """The type that reads the shared one."""

    def read(self, shared: Shared) -> int:
        """Reads the two attributes of the shared one."""
        return shared.first + shared.second
