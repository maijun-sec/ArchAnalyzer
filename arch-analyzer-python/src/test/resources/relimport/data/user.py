"""A class whose attribute holds an object of a compiled extension."""

from ._ext import Font


class Holder:
    """A holder of an object of an extension."""

    font: Font

    def read(self):
        """Reads a member of the object of the extension."""
        return self.font.family
