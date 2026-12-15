"""The parent that carries state."""


class RichParent:
    """The parent that carries the state that the child never touches."""

    def __init__(self) -> None:
        """Writes the one attribute of the parent."""
        self.secret = 1

    def work(self) -> int:
        """The operation of the parent."""
        return 1
