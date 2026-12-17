"""A module whose class leaves a member to the class that uses it."""


class Root:
    """A class that reads an attribute a mixin holds."""

    def read(self):
        return self.version


class Child(Root):
    """A class that derives from the class that reads the attribute."""


class Mixin:
    """A mixin that holds the attribute."""

    version = 4


class Combined(Mixin, Child):
    """The class that uses the mixin."""
