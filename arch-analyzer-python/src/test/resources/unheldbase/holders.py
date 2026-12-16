"""A holder of a base class the model does not hold."""

from ext import thing


class Holder(thing.Base):
    """A holder of a base the project does not hold."""

    def use(self):
        """Reads a member of the base."""
        return self.value()
