"""An object that nothing is known about.

The owner of the call is an attribute that the project never writes, so
nothing says what it holds. The call cannot be linked, and that is a limit
of the language rather than a gap in the model: the model does not claim
to know what an undeclared attribute holds.
"""


class Mystery:
    """Holds an object that the project says nothing about."""

    def add(self, item):
        """Puts an item into an object that is not in the model."""
        self.unknown.append(item)
        return len(self.unknown)
