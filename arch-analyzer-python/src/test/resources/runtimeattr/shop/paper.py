"""The paper of the shop."""


class Paper:
    """A paper of the shop."""

    def __init__(self, options):
        # The loop writes the attributes by their names, and the source
        # writes the names down.
        for name, default in [("spaces", " "), ("tabs", "\t")]:
            setattr(self, name, options.get(name, default))

    def width_of(self) -> int:
        """Reads the attribute that the loop wrote."""
        return len(self.spaces)
