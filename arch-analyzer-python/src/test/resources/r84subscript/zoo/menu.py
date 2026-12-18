"""The menu of the zoo."""


class Menu:
    """The menu of the zoo."""

    def __init__(self) -> None:
        self['entries'] = []

    def reset(self) -> None:
        """Clears the entries of the menu."""
        self['entries'].clear()
