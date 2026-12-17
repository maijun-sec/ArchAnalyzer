"""The names of the shop."""


class Formatter:
    """The formatter of the shop."""

    def render(self, value):
        """The rendering of a value."""
        return str(value)


# The module binds the name of a builtin of the language.
repr = Formatter().render
