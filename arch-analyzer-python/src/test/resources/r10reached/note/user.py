"""The user of the sample."""

from .text import Text


class User:
    """The user that holds a text."""

    def __init__(self):
        self.text = Text()

    def report(self):
        """Reports the text of the user."""
        maker = self.make
        label = maker("hello")
        return label.render()

    def make(self, message):
        """Makes a text of the message."""
        return message
