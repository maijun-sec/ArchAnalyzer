"""The reader of the zoo."""

from zoo.base import History


class Reader:
    """A reader that keeps the lines it has read."""

    def __init__(self) -> None:
        self.history = History()

    def get_history(self) -> History:
        """The history of the reader."""
        return self.history

    def add(self, line: str) -> None:
        """Adds a line to the history."""
        history = self.get_history().lines
        history.append(line)
