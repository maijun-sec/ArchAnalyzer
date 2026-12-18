"""The module that imports the text in the body of a method."""


class Builder:
    """The builder that holds a text."""

    def build(self):
        """Builds a text."""
        from .text import Text
        text = Text()
        return text.label()
